# Relay — Secure Offline & Internet Mesh Messaging App

**Relay** is an encrypted Android messaging app written in **Java** that lets phones chat both **over the internet** and **completely offline** without internet or cellular service.

It automatically picks the best way to send your message:
1. **Internet** (when online — works across cities)
2. **Wi-Fi Direct** (when nearby — fast local phone-to-phone connection)
3. **Bluetooth** (when neither internet nor Wi-Fi is available)

Even if your phone has **no internet at all**, it can send a message over **Bluetooth** to a nearby phone that *does* have internet (or is closer to the receiver), and that middle phone will forward your message without ever being able to read it.

---

## Key Features

- **Works Online & Offline**: Uses Internet first when available, then Wi-Fi Direct, and falls back to Bluetooth when offline.
- **3+ Phone Relaying (Multi-Hop)**: A middle phone can pass encrypted messages from an offline phone to another phone (locally or over the internet) without seeing the message text.
- **Strong End-to-End Encryption**: Uses **ML-KEM-768** for shared key setup, **Ed25519** digital signatures to verify who sent what, and **AES-256-GCM** to lock every message.
- **Saved Locally on Your Phone**: Chats, contacts, and messages are stored on your device in a local **Room (SQLite)** database.
- **Auto-Retry & Tap-to-Resend**: If a message can't be delivered right away, Relay queues it and retries automatically — or you can tap a failed message to resend it.
- **Spam & Flood Protection**: Limits how many peers can connect (`20`) and how fast a device can send packets (`30` packets per `10s`), blocking or banning spammers automatically.

---

## 1. How the App Is Organized (Architecture)

```mermaid
flowchart TD
    UI["App Screens<br/>Login · Contacts &amp; Chats · Chat Screen<br/>Black &amp; Yellow UI"] -->|"Send / Retry / Load Chats"| SVC["RelayService<br/>Runs in background"]
    SVC --> MSG["Messaging<br/>MessageManager · MessageQueue · DeliveryManager"]
    MSG -->|"Lock / Unlock / Sign"| CRYPTO["Security &amp; Keys<br/>CryptoManager · IdentityManager · MLKEMKeyExchange · KeyManager · AESEncryption"]
    MSG -->|"Save / Load"| DB["Local Storage<br/>Room SQLite (users, chats, messages) · SharedPreferences · AndroidKeyStore"]
    MSG -->|"Forward Packets"| MESH["Mesh Routing<br/>MeshManager · MessageRouter · PacketCache · PeerRegistry"]
    MESH -->|"Send / Receive"| NET["Connections &amp; Limits<br/>NetworkManager · ConnectionManager · RateLimiter"]
    NET -->|"1. Online (Cross-City)"| INET["Internet<br/>InternetTransport ↔ relay_server.py"]
    NET -->|"2. Nearby (Fast)"| WIFI["Wi-Fi Direct<br/>WifiDiscovery · WifiTransport"]
    NET -->|"3. Offline Backup"| BT["Bluetooth<br/>BluetoothDiscovery · BluetoothTransport"]
```

---

## 2. How Relay Chooses Which Connection to Use (Decision Flow)

When you tap **Send**, Relay automatically picks the best available path in this exact order:

```mermaid
flowchart TD
    SEND["You Tap Send Message"] --> DIRECT{"Is Receiver Connected<br/>Directly Nearby?"}

    DIRECT -->|"Yes (Wi-Fi Direct)"| USE_WIFI["1. Send Directly via Wi-Fi Direct<br/>(Fastest local transfer, no internet needed)"]
    DIRECT -->|"Yes (Bluetooth)"| USE_BT["2. Send Directly via Bluetooth<br/>(Offline backup when Wi-Fi is off)"]

    DIRECT -->|"No (Not Nearby / Different City)"| HAS_NET{"Does Your Phone<br/>Have Internet?"}
    HAS_NET -->|"Yes (Mobile Data / Wi-Fi)"| USE_INET["3. Send via Internet Relay<br/>(wss://relay-lts8.onrender.com)"]
    HAS_NET -->|"No (You Are Offline)"| HAS_NEIGHBOR{"Any Nearby Relay Phone<br/>Connected via BT / Wi-Fi Direct?"}

    HAS_NEIGHBOR -->|"Yes"| HOP["4. Send to Nearby Phone (Mesh Hop)<br/>Middle phone forwards via Internet or next hop"]
    HAS_NEIGHBOR -->|"No"| QUEUE["5. Save in MessageQueue (Status: ◷)<br/>Auto-retries every 15s (up to 5x) or Tap to Retry"]
```

- **Upgrading Automatically**: If two nearby phones start on **Bluetooth** and **Wi-Fi Direct** connects 3 seconds later, `ConnectionManager` automatically upgrades the chat to **Wi-Fi Direct** and closes the slower Bluetooth link.

---

## 3. How 3 Phones Chat Together (`Phone A ↔ Phone B ↔ Phone C`)

Suppose **Phone A** has no internet, **Phone B** is nearby and has internet, and **Phone C** is in another city:

```mermaid
sequenceDiagram
    participant A as Phone A (No Internet)
    participant B as Phone B (Nearby Bridge)
    participant S as relay_server.py
    participant C as Phone C (Another City)

    Note over A,B: Connected via Bluetooth or Wi-Fi Direct
    Note over B,C: Connected via Internet (through S)

    A->>B: Hello Packet (my name + public keys, signed)
    B->>S: Pass Hello Packet to C
    S->>C: Deliver Hello Packet
    C->>S: Hello Packet back to A
    S->>B: Pass Hello Packet
    B->>A: Deliver Hello Packet

    Note over A,C: Both phones now appear in each other's Contact List!
    A->>B: Key Setup Packet (for C)
    B->>S: Pass Key Setup Packet
    S->>C: Deliver Key Setup Packet
    Note over A,C: Both phones now share a private AES-256 lock key

    A->>B: Encrypted Message (locked for C)
    Note over B,S: Phone B and Server CANNOT read the message — they just pass it on
    B->>S: Pass Encrypted Message
    S->>C: Deliver Encrypted Message
    Note over C: Unlocks message → saves locally → shows on screen
    C->>S: Delivery Receipt (ACK)
    S->>B: Pass Receipt
    B->>A: Deliver Receipt
    Note over A: Message updates to Delivered (✓✓)
```

---

## 4. How Messages Are Locked (Both Encryption Models)

Relay uses **two encryption models working together**:
1. **Model 1 — Identity & Shared Key Setup (`Ed25519` + `ML-KEM-768`)**: Proves who each phone is and creates a matching 256-bit secret key on both phones without ever sending that key over the air.
2. **Model 2 — Message Encryption (`AES-256-GCM`)**: Locks every chat message with that shared key, a fresh random IV, and an authentication tag so nobody in the middle can read or alter it.

### Model 1: Key Setup & Identity Verification (`Ed25519` + `ML-KEM-768`)

```mermaid
sequenceDiagram
    participant A as Phone A (Initiator)
    participant B as Phone B (Responder)

    Note over A,B: Step 1: Both phones exchange signed public keys
    A->>B: HANDSHAKE (A's Ed25519 PubKey + A's ML-KEM PubKey + Signature)
    B->>A: HANDSHAKE (B's Ed25519 PubKey + B's ML-KEM PubKey + Signature)
    Note over A,B: Each phone verifies the Ed25519 signature to prevent fake peers

    Note over A: Step 2: Phone A locks a new random secret using B's ML-KEM PubKey
    A->>A: MLKEMKeyExchange.encapsulate(B_KEM_Pub)<br/>→ produces SharedSecret + LockedBox (encapsulation)
    A->>B: KEY_EXCHANGE (LockedBox + Ed25519 Signature)

    Note over B: Step 3: Phone B unlocks LockedBox using B's private ML-KEM key
    B->>B: MLKEMKeyExchange.decapsulate(B_KEM_Priv, LockedBox)<br/>→ recovers exact same SharedSecret

    Note over A,B: Step 4: Both phones hash SharedSecret with SHA-256 → identical 256-bit AES Key
```

### Model 2: Message Locking & Unlocking (`AES-256-GCM`)

```mermaid
flowchart LR
    subgraph Sender ["Phone A (Sending)"]
        PT["Plaintext Message<br/>('Hello!')"] --> IV["Generate Fresh<br/>12-Byte Random IV"]
        KEY1["256-bit AES<br/>Session Key"] --> ENC["AES/GCM/NoPadding<br/>Encrypt + 128-bit Auth Tag"]
        IV --> ENC
        PT --> ENC
        ENC --> PACK["Pack Bytes:<br/>[12B IV | Ciphertext | 16B Tag]<br/>→ Base64 String"]
    end

    PACK -->|"Sent via Internet / Wi-Fi Direct / Bluetooth<br/>(Middle hops cannot read this)"| UNPACK

    subgraph Receiver ["Phone B (Receiving)"]
        UNPACK["Base64 Decode → Split<br/>12B IV + Ciphertext + Tag"] --> DEC["AES/GCM/NoPadding<br/>Verify Tag &amp; Decrypt"]
        KEY2["Matching 256-bit<br/>AES Session Key"] --> DEC
        DEC --> OUT["Original Plaintext<br/>('Hello!')"]
    end
```

### How Each Encryption Method Keeps Transfers Safe (In Short)

- **ML-KEM-768 (Key Setup — Module-Lattice Math)**: Uses hard lattice math problems (*Learning With Errors*). Instead of sending a key over the air, Phone A locks a random secret inside a mathematical puzzle (`encapsulation`) using Phone B's public key — only Phone B's private key can unlock it (`decapsulation`).
- **Ed25519 (Identity — Elliptic-Curve Signatures)**: Signs every `HANDSHAKE` and `KEY_EXCHANGE` packet with the sender's private key. This stops attackers from swapping public keys in the middle and impersonating your contacts.
- **SHA-256 (Key Derivation)**: Hashes the raw ML-KEM shared secret into a clean, uniform 256-bit AES session key (`KeyManager`), backed by `AndroidKeyStore` (`relay_master_key`).
- **AES-256-GCM (Message Locking — Authenticated Encryption)**: Encrypts each message with a **fresh 12-byte random IV** (so sending `"Hi"` twice produces two completely different ciphertexts) and attaches a **128-bit authentication tag** (so any altered or corrupted message is rejected before decryption).

---

## 5. Where Data Is Stored & How It Is Managed

All your chats, contacts, and keys are saved **only on your own phone**. The optional `relay_server.py` stores **nothing on disk** — it only holds active connections in memory while forwarding encrypted packets.

```mermaid
flowchart TD
    APP["Relay App (On Phone)"] --> ROOM["Room (SQLite): relay_database"]
    APP --> PREFS["SharedPreferences: relay_prefs"]
    APP --> KS["AndroidKeyStore: relay_master_key"]

    ROOM --> T1["users table<br/>userId, displayName, public keys, verified, lastSeen"]
    ROOM --> T2["chats table<br/>chatId, peerId, peerName, lastMessage, timestamp, unreadCount"]
    ROOM --> T3["messages table<br/>messageId, chatId, senderId, content, timestamp, status, retryCount"]

    PREFS --> P1["Your name, userId, login state,<br/>identity keys, and banned peers list"]
```

- All database reads and writes run on background threads (`ThreadManager.io()`) so the app never freezes.

---

## 6. Spam & Rate Limiting Rules

```mermaid
flowchart TD
    IN["Incoming Connection or Packet"] --> CHK{"Connected Peers &lt; 20<br/>AND Not Blocked/Banned?"}
    CHK -->|"No"| DROP["Close Connection &amp; Ignore"]
    CHK -->|"Yes"| WIN{"Packets in Last 10s &lt; 30?"}
    WIN -->|"Yes"| OK["Accept &amp; Deliver"]
    WIN -->|"No"| VIOL["Add 1 Warning to Peer"]
    VIOL --> MAX{"Warnings &gt;= 3?"}
    MAX -->|"No"| TEMP["Block Peer for 60s"]
    MAX -->|"Yes"| BAN["Permanently Ban Peer (Saved on Phone)"]
```

| Setting (`Constants.java`) | Value | What It Does |
| :--- | :--- | :--- |
| `MAX_CONNECTED_PEERS` | `20` | Max phones connected at the same time |
| `MAX_PACKETS_PER_WINDOW` | `30` | Max packets a peer can send in 10 seconds |
| `RATE_LIMIT_WINDOW_MS` | `10 seconds` | Time window for counting packets |
| `TEMP_BLOCK_DURATION_MS` | `60 seconds` | Temporary block time on warning 1 & 2 |
| `MAX_RATE_LIMIT_VIOLATIONS` | `3` | Warnings before permanent ban |
| `DEFAULT_PACKET_TTL` | `5` | Max hops a message can travel |
| `MAX_PACKET_CACHE_SIZE` | `1000` | Remembered packet IDs to stop duplicates |
| `PACKET_CACHE_EXPIRY_MS` | `10 minutes` | How long packet IDs are remembered |
| `MAX_MESSAGE_RETRIES` | `5` | Auto-retry attempts (`15s` apart) |

---

## 7. Automated Tests (20 Tests Total)

### PC Unit & Multi-Hop Tests (`app/src/test/java/com/relay/` — 17 Tests)
| Test File | What It Tests |
| :--- | :--- |
| [CryptoTest.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/test/java/com/relay/CryptoTest.java) | AES-256-GCM lock/unlock, ML-KEM key setup, Ed25519 signatures, and session encryption |
| [RoutingTest.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/test/java/com/relay/RoutingTest.java) | Duplicate packet dropping, multi-hop forwarding, `TTL = 0` drop, and Wi-Fi Direct over Bluetooth priority |
| [MessagingTest.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/test/java/com/relay/MessagingTest.java) | Message queue deduplication and 2-phone encrypted message + receipt flow |
| [RateLimiterTest.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/test/java/com/relay/RateLimiterTest.java) | 20-peer limit, 10s rate limit, 60s temp block, auto-ban at 3 warnings, and unban |
| [ModelAndUtilsTest.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/test/java/com/relay/ModelAndUtilsTest.java) | Packet TTL countdown, JSON conversion, and data models |
| [MeshMessagingIntegrationTest.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/test/java/com/relay/integration/MeshMessagingIntegrationTest.java) | Full 3-phone (`A ↔ B ↔ C`) encrypted message + receipt flow, plus auto-banning a flooding peer |

### Android Phone/Emulator Tests (`app/src/androidTest/java/com/relay/` — 3 Tests)
| Test File | What It Tests |
| :--- | :--- |
| [DatabaseTest.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/androidTest/java/com/relay/DatabaseTest.java) | Saving and reading users, chats, and messages in Room SQLite |
| [ConnectionTest.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/androidTest/java/com/relay/ConnectionTest.java) | Peer discovery tracking and rate-limiter banning |
| [MainActivityEspressoTest.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/androidTest/java/com/relay/MainActivityEspressoTest.java) | Launches the home screen and checks that search and the contacts list appear |

### Test Screenshots

#### Crypto Tests (`CryptoTest` — 4/4 Passed)
![Crypto Tests Passed](screenshots/crypto_tests_passed.png)

#### All Unit & Multi-Hop Tests (16/16 Passed)
![Unit and Integration Tests Passed](screenshots/unit_and_integration_tests_passed.png)

#### Android Device/Emulator Tests (3/3 Passed)
![Android Instrumented Tests Passed](screenshots/android_instrumented_tests_passed.png)

---

## 8. Project Structure

```text
Relay/
├── app/src/
│   ├── main/
│   │   ├── java/com/relay/
│   │   │   ├── crypto/          # Encryption, signatures, and key management
│   │   │   ├── database/        # Local Room (SQLite) database, DAOs, repositories
│   │   │   ├── mesh/            # Multi-hop forwarding, duplicate cache, peer list
│   │   │   ├── messaging/       # Sending, receiving, queuing, retries, and receipts
│   │   │   ├── models/          # User, Chat, Message, Peer, Packet
│   │   │   ├── network/         # Internet, Wi-Fi Direct, Bluetooth, and RateLimiter
│   │   │   ├── services/        # RelayService (background service) & notifications
│   │   │   ├── ui/              # Login, Contacts/Chats, Chat screen, Black & Yellow UI
│   │   │   └── utils/           # Constants, JSON helper, permissions, thread pools
│   │   ├── res/                 # XML layouts, colors, themes, cloud logo
│   │   └── AndroidManifest.xml
│   ├── test/java/com/relay/     # PC Unit & Integration Tests
│   └── androidTest/java/com/relay/ # Android Room & UI Tests
├── server/
│   ├── relay_server.py          # Optional WebSocket server for cross-city internet chat
│   └── requirements.txt
└── screenshots/
```

---

## 9. How to Build & Run

1. Open `Relay/` in **Android Studio** (Java 17, `compileSdk 34`, `minSdk 26`).
2. Wait for Gradle Sync to finish.
3. Run tests: right-click `app/src/test/java/com/relay` → **Run 'Tests in com.relay'** (Gradle).
4. Build APK: **`≡` → Build → Generate App Bundles or APKs → Generate APKs** (`app/build/outputs/apk/debug/app-debug.apk`).
5. **Cross-City Internet Relay (Live on Render)**:
   - Configured `INTERNET_RELAY_URL` in [Constants.java](file:///c:/Users/cdeva/OneDrive/Desktop/Relay/app/src/main/java/com/relay/utils/Constants.java#L33) to `wss://relay-lts8.onrender.com` (hosted from `server/relay_server.py`).
   - *Note*: Render's free tier sleeps after 15 minutes of no traffic and takes ~30 seconds to wake up on the first connection — `InternetTransport` automatically retries every 5 seconds until it connects.

---

## 10. Detailed Module & Protocol Documentation

### Module Responsibilities
| Package | What It Does |
| :--- | :--- |
| `ui` | `LoginActivity` (name setup), `MainActivity` (contacts & chats list, search, `Scan for New Devices`), `ChatActivity` (chat bubbles, send, tap-to-retry), `DiscoveryActivity`, `ProfileActivity`, `SettingsActivity`, and `RecyclerView` adapters. |
| `services` | `RelayService` (foreground service keeping discovery, mesh, retries, and internet relay alive) and `NotificationHelper`. |
| `messaging` | `MessageManager` (signed handshakes, key setup, encrypt/decrypt, persistence), `MessageQueue` (outbound store-and-forward queue), and `DeliveryManager` (`15s` retry loop + `ACK` receipts). |
| `crypto` | `CryptoManager` (facade), `IdentityManager` (`Ed25519` identity & signing), `MLKEMKeyExchange` (`ML-KEM-768`), `KeyManager` (`AndroidKeyStore` + `SHA-256` session keys), and `AESEncryption` (`AES/GCM/NoPadding`). |
| `database` | `RelayDatabase` (Room SQLite), DAOs (`UserDao`, `ChatDao`, `MessageDao`), and Repositories (`UserRepository`, `ChatRepository`, `MessageRepository`). |
| `mesh` | `MeshManager`, `MessageRouter` (TTL-controlled flooding), `PacketCache` (bounded LRU + 10-minute duplicate filter), and `PeerRegistry`. |
| `network` | `NetworkManager`, `ConnectionManager` (transport priority & ID re-keying), `RateLimiter`, `InternetTransport` (WebSocket), `WifiDiscovery`/`WifiTransport`, and `BluetoothDiscovery`/`BluetoothTransport` (unpaired RFCOMM). |
| `models` | `User`, `Chat`, `Message`, `Peer`, and `Packet` (`HANDSHAKE`, `KEY_EXCHANGE`, `DATA`, `ACK`). |
| `utils` | `Constants`, `JsonUtils` (Gson), `PermissionHelper`, and `ThreadManager`. |

### Mesh Packet Format (`Packet.java`)
Every message or control signal travels as a JSON `Packet` with:
- `packetId` (UUID for duplicate suppression), `sourceId`, `destinationId` (`peerId` or `"*"`), `type` (`HANDSHAKE`, `KEY_EXCHANGE`, `DATA`, `ACK`), `ttl` (starts at `5`, decremented at each hop), `hopCount`, `timestamp`, `payload` (JSON or Base64 `AES-256-GCM` ciphertext), and `signature` (Base64 `Ed25519` signature).

---

### Keys: Public Key, Private Key & Where They Are Stored

- **No Keys Are Hardcoded in This Repo**: Every device generates its own keys at runtime on first launch (`allowBackup="false"` in `AndroidManifest.xml`).
- **Public Keys (Safe to Share)**:
  - **Ed25519 Identity Public Key**: Shared in `HANDSHAKE` packets so other phones can verify your digital signature.
  - **ML-KEM-768 Public Key**: Shared in `HANDSHAKE` packets so another phone can lock a shared secret for you.
  - *Where stored*: Your own public key is in `SharedPreferences` (`relay_prefs`), and other people's public keys are saved in your local Room `users` table.
- **Private Keys (Never Leave Your Phone)**:
  - **Ed25519 Identity Private Key**: Used only on your phone to sign packets (`IdentityManager`). Stored in `SharedPreferences` (`relay_prefs.xml`) in `Context.MODE_PRIVATE` app-private storage.
  - **ML-KEM-768 Private Key & AES-256 Session Keys**: Held in RAM (`ConcurrentHashMap` inside `KeyManager`) for the active session and never sent over the network.
  - **Android Keystore Master Key (`relay_master_key`)**: Generated and stored inside Android's hardware-backed `AndroidKeyStore`.

---

## 11. Why Big Companies Don't Implement This

1. **Battery & Background Radio Limits**: Keeping Wi-Fi Direct and Bluetooth scanning active in the background drains battery noticeably. Both Android and iOS aggressively throttle background radio scans unless an app runs a visible foreground service (`"Relay Mesh Active"`).
2. **OS Friction & Hardware Differences**: Android's Wi-Fi Direct often triggers system confirmation popups, and Bluetooth RFCOMM behavior varies across phone manufacturers (Samsung, Xiaomi, Pixel), whereas cloud push notifications (FCM/APNs) work silently with zero user prompts.
3. **Reliability & Instant Expectations**: Mainstream apps guarantee near-instant delivery via centralized data centers; opportunistic mesh routing depends on physical proximity and human movement, which can introduce delays.
4. **Moderation, Abuse & Business Model**: Without central servers, companies cannot easily enforce server-side spam/content moderation, collect analytics/metadata, or monetize cloud infrastructure.

# ResQNet — Hackathon Presentation & Judge Q&A Guide

## 1. 60-Second Elevator Pitch
> "When floods, earthquakes, or fires strike, cell towers and fiber links are the first things to fail—leaving victims cut off right when every minute matters. **ResQNet** turns everyday Android smartphones into a resilient offline emergency communication network. Using **Wi-Fi Direct** and persistent **TCP sockets**, citizens can broadcast structured, severity-scored SOS reports directly to nearby responders with zero internet, zero mobile signal, and zero routers. Responders acknowledge and resolve emergencies locally in real time. The moment *any* device regains internet connectivity, **WorkManager** automatically syncs the Room database queue to a serverless **AWS** backend—API Gateway, Lambda, DynamoDB, SNS, and CloudWatch—with strict idempotency so no emergency is ever lost or duplicated."

---

## 2. Key Technical Highlights Judges Ask About

1. **Why Wi-Fi Direct instead of Bluetooth or LoRa?**
   - Bluetooth Low Energy (BLE) has tight payload limits (~20–512 bytes) and slower pairing/throughput. Wi-Fi Direct is built into standard Android devices (zero external hardware like LoRa radios needed), requires no router, and gives a real IP link capable of full-duplex TCP JSON streams across ~50–100+ meters line-of-sight.
2. **How did you solve Wi-Fi Direct's asymmetric IP discovery problem?**
   - In Android `WifiP2pManager`, both phones learn the Group Owner's IP (`192.168.49.1`), while the Group Owner does *not* automatically know the Group Client's IP. ResQNet runs `ServerSocket(8888)` on the Group Owner and initiates a persistent full-duplex TCP `Socket` from the Group Client to `192.168.49.1:8888`. Both sides exchange `HELLO` and `HAVE` inventories and use that bidirectional stream for both `SOS` and `ACK` messages.
3. **How do you prevent duplicate reports and routing loops?**
   - Every message carries a globally unique UUID `id`, `ttl`, and `v=1`. Room enforces uniqueness on `id` (`PRIMARY KEY`), and our transport skips already-seen IDs and decrements `ttl` before controlled forwarding within a connected P2P group. In AWS DynamoDB, `ConditionExpression: attribute_not_exists(id)` makes retries 100% idempotent.
4. **Why are Local Status and Cloud Sync Status separate lifecycles?**
   - An emergency acknowledged offline (`ACKNOWLEDGED`) has still *not* reached the cloud (`PENDING`). Combining them into one status field causes dangerous false confidence. Separating them keeps responder truth and cloud durability independent.
5. **What are your honest known limitations?**
   - Stock unrooted Android `WifiP2pManager` forms a single-group star topology (1 Group Owner + N Group Clients), not simultaneous multi-hop ad-hoc Wi-Fi routing across disjoint groups. ResQNet handles direct P2P group delivery reliably first, and performs controlled `ttl`-bounded relay + `HAVE` delta exchange across peers rather than falsely claiming arbitrary mesh radio routing.

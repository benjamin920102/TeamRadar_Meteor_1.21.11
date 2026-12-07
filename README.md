# Team Radar：Meteor 1.21.11 MQTT 隊伍座標共享

把隊友觀察到的玩家，用 Xaero 原生臨時標點顯示。預設只發布看得見的非好友玩家；別人離開你的載入範圍後，仍可接收隊友提供的位置。無人提供新資料時，預設 10 秒後移除，不會假裝仍然即時追蹤。

## 安裝（每位隊友都要裝）

1. 使用 **Java 21、Minecraft Java 1.21.11、Fabric Loader 0.18.2 或更新版**。
2. `mods` 放入：Meteor **1.21.11-SNAPSHOT**、Fabric API（1.21.11）、Xaero's Minimap **Fabric 1.21.11 相容版（不限制版本）**、其必要的 XaeroLib，以及自行編譯後 build/libs 中的 `team-radar-mc1.21.11-1.1.2.jar`。
3. 要在大地圖查看，另外安裝 **Xaero's World Map 的 Fabric 1.21.11 相容版**；World Map 會透過 Minimap 的原生 waypoint 整合顯示。只裝 World Map 不夠。
4. 進入遊戲，按 Meteor 預設的右 Shift，開啟 **Team Radar → team-radar** 的設定。填完後才啟用模組。

本版依指定 Meteor 官方範本 commit 設定 Minecraft 1.21.11 與 Meteor 1.21.11-SNAPSHOT，執行時不限制 Minimap、World Map 或 XaeroLib 的版本；編譯依賴仍使用 26.6.0 / XaeroLib 1.8.5 作為可重現的基準。其他版本需支援目前使用的 Xaero API，且符合各模組自身的 Minecraft 與依賴要求；不保證所有版本均相容。不要混用其他 Minecraft 版本。此 ZIP 為原始碼，未附編譯完成的模組或第三方模組。

## Meteor 內設定

| 選項 | 填法 |
|---|---|
| `broker-uri` | 自備 MQTT Broker，例如 `ssl://mqtt.example.com:8883`。範例不是實際服務。|
| `username`、`password` | Broker 管理員提供的登入資料；允許匿名的 Broker 才可空白。|
| `team-channel` | 全隊一致，例如 `squad-a`；限英文、數字、底線、減號。|
| `shared-secret` | 全隊一致的專用隨機密語，至少 16 字元，建議 32 字元以上。不要使用常見短密碼。|
| `server-id` | 通常留空，以遊戲伺服器地址隔離。隊友使用不同連線別名時，填相同且獨有的 ID；不同伺服器不可共用。|
| `teammates` | 用逗號列出隊友遊戲名稱。Meteor Friends 也會自動排除。|
| `publish-observations` | 開：分享觀察；關：只接收。|
| `visible-only` | 預設開，只分享視線可見玩家；關閉後可分享已載入玩家，仍無法取得未載入實體。|
| `update-ticks` | 預設 5，20 TPS 時約每 250ms 取樣一次。網路延遲另計。|
| `expire-seconds` | 預設 10；逾時清除最後目擊位置。|
| `share-range` | 預設 256 格；僅限制自己發布的觀察距離。|

**修改 MQTT 區塊後，關閉再開啟模組才套用。** 離開伺服器會自動關閉，重新進入後自行啟用。訂閱使用 `team-radar/v1/<team-channel>`，Broker ACL 要允許隊友發布與訂閱該主題。

預設不會自動把所有人判斷成「真正的敵隊」：除了自己、Friends 與手填隊友以外的玩家都視為觀察目標。請先把隊友加入排除名單。

## 如何看標點

標點名稱為 `[MQTT] 玩家名 18hp`，符號 `!`，紅色。血量是發布者客戶端當時知道的數值，伺服器可能不提供真實血量。標點不是持續透視，也不是全伺服器定位。

標點加入 Xaero 目前選用的 waypoint set；換 set 時會搬移本模組的標點，不刪除你的其他標點。支援主世界、地獄、終界的維度隔離，不做地獄座標除以 8 的換算。若 Xaero 目前選用的世界／維度與遊戲不符，會暫停加入標點。

看不到標點時：檢查 Xaero waypoint 顯示是否開啟、距離上限、選用世界／維度，並確認 Minimap 與 World Map 均已安裝。模組資訊列的 `Waiting for Xaero` 表示尚未取得相符的 Xaero 世界。

## SHA-256 與加密

SHA-256 是雜湊，不能單獨加解密。本版以 `SHA-256(UTF-8 密語)` 得到 32-byte 金鑰，再用 **AES-256-GCM** 加密並驗證訊息，每則隨機產生 12-byte IV、使用 128-bit 驗證標記。Topic 納入驗證資料。錯誤密語、改動密文或更換主題皆會驗證失敗。

SHA-256 沒有密碼拉伸功能，因此應使用高熵隨機密語。可在有 OpenSSL 的環境執行 `openssl rand -base64 32` 產生，再私下交給隊友。

座標、玩家名稱、血量、維度及伺服器 ID 都在密文內；Broker 仍看得到 Topic、連線來源、訊息大小與頻率。同一密語的隊友彼此信任，任何一位都能產生合法訊息。`ssl://` 額外保護 Broker 帳密與傳輸；驗證一般受信任的伺服器憑證及主機名稱。`tcp://` 只適合受信任網路測試，Broker 登入帳密不受 AES 資料加密保護。

**Meteor 選項／設定檔內的密語與 Broker 密碼是本機明文。** 這是訊息傳輸加密，不是本機設定檔加密；勿分享你的 Meteor 設定檔或密語截圖。

## 連線與測試

全隊必須有可達的 Broker，本套件不附免費雲端帳號，也沒有內建外連地址。啟用時才連線。建議用有帳密、TLS、Topic ACL 的私有服務。不要用公開 Broker 傳送正式隊伍資訊。

資訊列 `Connected` 表示已連上並訂閱成功；`Connection error` 檢查位址、憑證與帳密；`rejected` 增加代表收到無法驗證／解析的資料，也可能是密語不同。

兩位隊友 A/B 與一位測試玩家 C 在相同世界測試：A/B 填相同頻道、密語與伺服器 ID，把彼此加入 Friends；讓 A 看見 C，B 開啟大地圖確認 `[MQTT] C`。C 移動時觀察更新，再讓所有發布者失去 C 的視野，等待 expire-seconds 確認消失。B 改用不同密語並重啟模組後應無法接收。再測試維度切換與斷線。

預設 QoS 0、非 retained、乾淨會話；位置以新資料為主，丟包後由下一次更新補上。有重連、訊息大小／數量限制、時間／序號檢查；網路作業在背景執行，Xaero 修改在遊戲執行緒執行。隊友電腦時間請同步，超前超過 5 秒的訊息會丟棄。延遲取決於取樣週期、TPS、網路與 Broker，並非保證幾毫秒。外部同步仍會使用客戶端 CPU／網路。

請用於允許此功能的伺服器。

## 編譯（Java 21，不需要 Python）

解壓後直接進入包含 `gradlew` 的專案根目錄。首次編譯需要網路與 JDK 21。

Windows：`gradlew.bat build`

Linux / macOS：`chmod +x gradlew && ./gradlew build`

Gradle 自動下載依賴；輸出為 `build/libs/team-radar-mc1.21.11-1.1.2.jar`（非 sources JAR）。

`./gradlew protocolTest` 執行原有 Java 協定測試。若有專用本機測試 broker，可執行 `./gradlew protocolTest -PtestBrokerPort=1883` 測試實際 MQTT。此 broker 應只用於測試。GitHub Actions 已設定 push / pull request / 手動建置及 JAR artifact 上傳；預設分支 push 或手動執行且建置成功時，自動發布 GitHub prerelease。

指定官方範本使用 Gradle 9.2.0；本包保留原始 ZIP 內的 Wrapper 啟動器，將發行版 URL 與 SHA-256 更新到 9.2.0，沒有將舊版 Minecraft JAR 放入 ZIP。可於成功下載後執行 `./gradlew wrapper --gradle-version 9.2.0` 重新產生 wrapper。

本環境嘗試建置時因 DNS 無法解析 services.gradle.org 中止，尚未完成 Gradle 編譯或遊戲內驗證。詳見 BUILD_STATUS.md。

## 上游來源

- Meteor 官方附加模組範本：https://github.com/MeteorDevelopment/meteor-addon-template
- Meteor 1.21.11 原始碼：https://github.com/MeteorDevelopment/meteor-client/tree/1.21.11
- 指定範本 commit：https://github.com/MeteorDevelopment/meteor-addon-template/tree/6b0dbefc224c16f23221493124b079b71576b442
- Xaero's Minimap：https://modrinth.com/mod/xaeros-minimap
- Xaero's World Map：https://modrinth.com/mod/xaeros-world-map
- XaeroPlus 上游整合 API 參考：https://github.com/rfresh2/XaeroPlus/blob/1.21.11/common/src/main/java/xaeroplus/feature/waypoint/WaypointAPI.java
- Eclipse Paho：https://github.com/eclipse-paho/paho.mqtt.java

本套件未修改 Meteor 或 Xaero，亦未包含任何驗證繞過功能。

## GitHub Actions 自動 prerelease

將解壓後的專案根目錄（包含隱藏的 `.github`）推送到 GitHub。工作流程 `.github/workflows/build.yml` 會在 push、pull request、手動執行時使用 Java 21 進行 clean build 和 protocolTest，檢查產物並上傳 Artifact。預設分支（通常 main 或 master）push 或手動執行成功後，會自動建立獨立的 prerelease，標籤格式 `mc1.21.11-build.<run_number>.<run_attempt>`，附上正式 JAR 與 SHA256SUMS.txt。PR 與其他分支只建置、不發布。發布工作使用內建 GITHUB_TOKEN 的 contents: write 權限，無需額外 PAT；若組織政策禁止寫入，需由管理員調整。此流程不將 prerelease 設為 Latest 正式版。

## 1.1.1 修正

補上 Meteor 必要的 `authors` 欄位（沿用 LICENSE 的 Team Radar contributors），CI 發布前檢查成品 JAR 內的 metadata。Xaero 版本不限制。

## 1.1.2 修正：只顯示隊友傳來的標點

本機觀察只透過 MQTT 發送，不再直接加入本機標點。收到自己的 MQTT 回送訊息仍會依 sender UUID 忽略。A 看見 C 並發送時，只有收到該筆資料的 B 顯示 `[MQTT] C`；若 B 也獨立觀察並分享 C，A 仍可顯示 B 提供的標點。關閉 `publish-observations` 仍可接收隊友資料。保留時間、世界、維度、好友與隊友排除條件。

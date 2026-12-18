<div align="center">

<img src="frontend/public/logo.svg" alt="MQ Client Logo" width="88" height="88" />

# MQ Desktop & Web Client

**一款高颜值、开箱即用的跨平台多协议消息队列桌面端 / Web 端连接与管理工具**

支持 **RabbitMQ · RocketMQ · Apache Kafka · ActiveMQ / Artemis · Redis (Streams & Pub/Sub) · MQTT**

[![Release](https://img.shields.io/github/v/release/wxw1212/mq-desktop-client?style=flat-square&color=6366f1)](https://github.com/wxw1212/mq-desktop-client/releases)
[![License](https://img.shields.io/github/license/wxw1212/mq-desktop-client?style=flat-square&color=10b981)](LICENSE)
[![Electron](https://img.shields.io/badge/Electron-33-47848F?style=flat-square&logo=electron&logoColor=white)](https://www.electronjs.org/)
[![Vue 3](https://img.shields.io/badge/Vue-3.5-4FC08D?style=flat-square&logo=vue.js&logoColor=white)](https://vuejs.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Platforms](https://img.shields.io/badge/Platform-Windows%20%7C%20macOS%20%7C%20Linux-slate?style=flat-square)](#安装与使用)

</div>

---

## ✨ 核心特性

- **一端管理六大主流 MQ**：原生官方 SDK 驱动，告别协议魔改与功能残缺，全面兼容 **RabbitMQ、RocketMQ（4.x/5.x）、Kafka、ActiveMQ / Artemis、Redis、MQTT**。
- **真正零依赖安装**：发行版内置 `jlink` 精简 JRE（约 42 MB）与本地引擎，**下载安装包双击即用**，无需在用户电脑提前安装 Java 或 Node.js。
- **多会话 IDE 工作台**：支持同时打开多个不同 MQ 连接标签页，按分组与环境（`DEV` / `TEST` / `STAGING` / `PROD` 生产红色警示）井然有序管理。
- **非破坏性消息窥视 & 实时消费**：支持在不提交消费位点、不破坏队列的前提下窥视最新消息（Peek），也支持通过 WebSocket 实时监听消息流。
- **全能调试与运维工具**：内置 CodeMirror 6 JSON 编辑器、Header 编辑器、按 Key/MsgId/关键词检索、消费组堆积（Lag）监控、死信队列（DLQ）重发、位点重置与资源创建/清空。
- **本地凭据加密存储**：所有密码、SASL 密钥、RocketMQ AK/SK 均使用 **AES-256-GCM** 加密保存于本地，支持导入与**脱敏导出**。
- **主题与个性化设置**：内置深色 / 浅色 / 跟随系统主题、5 种强调色、3 档字号密度及消息工作台偏好设置。

---

## 🖼️ 界面预览

### 1. 清爽浅色主题工作台（默认）
左侧连接树按分组与环境标签（`PROD` 红色警示、`STAGING`、`TEST`、`DEV`）聚合展示，支持搜索与按 MQ 类型筛选，双击即可开启独立会话标签页。

![浅色主题工作台](docs/screenshots/01-workbench-light.png)

### 2. 动态协议连接配置与一键连通性测试
选择不同的消息队列类型时，表单自动切换对应的专属配置项（如 RabbitMQ VHost/管理端口、RocketMQ NameServer/ACL、Kafka SASL/TLS、ActiveMQ Classic/Artemis、MQTT v3.1.1/v5.0），支持保存前一键测试连通性与延迟。

![新建连接与协议配置](docs/screenshots/02-connection-modal.png)

### 3. 桌面端设置中心（主题 / 强调色 / 偏好）
默认采用清爽白色主题，同时支持深色、跟随系统模式，提供靛蓝、天蓝、翠绿、琥珀、玫红 5 种强调色与紧凑/标准/宽松字号密度，以及默认拉取条数、实时缓存上限等偏好配置。

![桌面端设置中心](docs/screenshots/03-settings-modal.png)

### 4. 一键切换深色主题
点击顶部栏主题按钮或在设置中一键切换深色模式，代码编辑器与所有工作区面板自动同步适配深色配色。

![深色主题工作台](docs/screenshots/04-workbench-dark.png)

### 5. 消息浏览、检索与 JSON 详情抽屉
连接任意 MQ 后，中间栏展示 Topic / Queue / 消费组堆积量，右侧支持非破坏性窥视（Peek）、WebSocket 实时监听、按 Key/MsgId/关键词检索，点击消息即可在右侧抽屉查看格式化 JSON 与自定义 Headers。

![消息浏览与详情抽屉](docs/screenshots/05-message-browse-detail.png)

### 6. 消息发送与自定义 Header 调试
切换到「发送消息」面板，内置 CodeMirror 6 编辑器（支持一键格式化 JSON），可配置 Key / RoutingKey / Tag / 延迟级别 / QoS 与自定义 Headers。

![消息发送与调试](docs/screenshots/06-message-publish.png)

---

## 📊 六大 MQ 能力支持矩阵

| 消息队列 | 官方 SDK / 协议 | 资源浏览与监控 | 非破坏性窥视 (Peek) | WebSocket 实时消费 | 运维操作 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **RabbitMQ** | `amqp-client` + Management API | VHost / Exchange / Queue / Binding / Ready & Unacked | `ack_requeue_true` 无损窥视 | 临时通道实时消费 | 增删 Queue/Exchange、Binding 绑定、Purge、DLQ 重发 |
| **RocketMQ** | `rocketmq-client` + `tools`（4.x/5.x） | Topic / Queue / ConsumerGroup 堆积 Diff | `DefaultLitePullConsumer` / 按 MsgId & Key 查询 | 实时拉取推送 | 增删 Topic、延迟消息、`%DLQ%` 重发、按时间重置位点 |
| **Apache Kafka** | `kafka-clients`（支持 SASL/TLS） | Topic / Partition / ConsumerGroup Lag | `assign` + `seek`（不提交 Offset） | 实时 Tail | 创建/删除 Topic、重置位点（Earliest / Latest / Timestamp / Offset） |
| **ActiveMQ / Artemis** | Jakarta JMS + Jolokia API | Queue / Topic / Enqueue & QueueSize | JMS `QueueBrowser` | JMS `MessageListener` | 创建/删除 Queue & Topic、Purge、DLQ 浏览与重发 |
| **Redis** | `lettuce-core`（TLS / ACL） | Streams (`SCAN`+`XINFO`) & Pub/Sub Channels | `XRANGE` / `XREVRANGE` | `SUBSCRIBE` / `PSUBSCRIBE` / `XREAD` | 创建/删除 Stream & Group、`XTRIM`、`XGROUP SETID` |
| **MQTT** | Eclipse Paho `v3` & `v5` | 动态 **Topic 树** & 消息计数 | 会话历史缓冲查询 | 通配符 `#` / `+` 订阅 | QoS 0/1/2、Retain、MQTT 5.0 User Properties |

---

## 📖 使用与操作指南

### 第一步：安装与启动
1. 前往 [**GitHub Releases**](https://github.com/wxw1212/mq-desktop-client/releases) 下载对应系统的安装包：
   - **Windows**：`MQ Desktop Client Setup x.x.x.exe`
   - **macOS**：`MQ Desktop Client-x.x.x.dmg`
   - **Linux**：`MQ Desktop Client-x.x.x.AppImage`
2. 双击安装并启动应用。应用启动时会在后台自动拉起内置引擎（仅监听 `127.0.0.1` 随机端口并校验随机 `X-Auth-Token`），关闭窗口时自动清理。

### 第二步：新建并测试连接
1. 点击左上角 **「新建连接」**，选择目标 MQ 类型（RabbitMQ / RocketMQ / Kafka / ActiveMQ / Redis / MQTT）。
2. 填写连接名称、分组、环境标签、主机端口、账号密码（以及对应 MQ 的专属参数或 TLS 选项）。
3. 点击左下角 **「测试连通性」** 验证网络与鉴权无误后点击 **「保存连接」**。

### 第三步：资源监控、消息窥视与实时消费
1. 在左侧连接树 **双击连接** 打开工作区标签页，中间栏将展示 Queue / Topic / Exchange / Stream 列表及消息堆积量；点击 **「消费组」** 标签可查看 Consumer Group 的总 Lag 与成员数。
2. 点击任意 Topic / Queue 后，右侧工作区自动拉取最新消息（**非破坏性窥视**），点击某条消息可在右侧抽屉查看格式化的 JSON Payload、Headers 与元数据。
3. 点击 **「开始实时监听」** 可通过 WebSocket 持续接收新到达的消息（MQTT 支持直接输入 `#` 或 `sensor/+` 等通配符监听）。

### 第四步：发送消息与运维操作
- **发送消息**：切换到右上角 **「发送消息」**，在 CodeMirror 编辑器中编写消息体（支持一键格式化 JSON），配置 RoutingKey / Key / Tag / 延迟级别 / QoS 与自定义 Headers 后发送。
- **运维工具**：在资源栏上方可快捷打开 **绑定管理**（RabbitMQ）、**死信队列（DLQ）查看与一键重发**、**重置位点**（Kafka / RocketMQ / Redis Streams）以及 **创建/清空/删除资源**。
- **导入导出**：点击顶部栏 **「导出」** 可将连接列表导出为已脱敏的 JSON 备份，方便团队共享配置。

---

## 🏗️ 技术架构

```mermaid
flowchart TB
    subgraph Desktop["Electron 桌面应用"]
        UI["Vue 3 + TypeScript + Tailwind CSS + CodeMirror 6"]
        Main["Electron Main Process\n随机端口分配 / Token 注入 / 进程托管"]
    end

    subgraph Engine["内置本地 Java 引擎 (Spring Boot 3 + jlink JRE)"]
        API["REST API + WebSocket (/ws/consume)"]
        Store["AES-256-GCM 凭据加密存储"]
        Adapters["统一 MqAdapter SPI\nRabbitMQ | RocketMQ | Kafka | ActiveMQ | Redis | MQTT"]
    end

    UI <-->|"HTTP / WS + X-Auth-Token"| API
    Main -->|"内置 JRE 拉起 & 优雅退出"| Engine
    API --> Store
    API --> Adapters
```

---

## 🌐 Web 版本部署与使用

除独立桌面客户端外，本项目还提供**一体化 Web 版本**（前端静态资源直接内嵌于 Spring Boot Jar），适合团队内网共享或服务器容器部署：

### 方式一：本地一键启动 Web 版
直接双击根目录 [`start-web.bat`](start-web.bat)（或执行 `.\start-web.ps1 -Rebuild`），启动后自动在浏览器打开 `http://127.0.0.1:18080`。

### 方式二：单 Jar 服务器部署（支持可选访问令牌）
从 [GitHub Releases](https://github.com/wxw1212/mq-desktop-client/releases) 下载 `mq-web-client-1.0.0.jar`：
```bash
java -Xmx512m -jar mq-web-client-1.0.0.jar \
  --server.address=0.0.0.0 \
  --server.port=18080 \
  --mq.client.auth-token=your-secret-token
```
访问 `http://<服务器IP>:18080`，如设置了 `auth-token`，浏览器会自动弹出令牌认证框。

### 方式三：Docker Compose 一键部署
```bash
docker compose -f docker-compose.web.yml up -d --build
```

---

## 🛠️ 本地开发与打包

### 环境要求（仅源码开发/打包时需要，普通用户无需安装）
- Node.js 20+
- JDK 17+ & Maven 3.9+

### 1. 一键开发调试（Windows）
直接双击根目录 [`start-dev.bat`](start-dev.bat)，或在 PowerShell 执行：
```powershell
.\start-dev.ps1
```

### 2. 拉起本地 Docker 测试 MQ 容器（按需）
```powershell
cd docker
docker compose --profile rabbitmq --profile redis --profile mqtt up -d
```

### 3. 本地构建零依赖桌面安装包
```powershell
.\build-desktop.ps1
```
构建完成后，安装包将输出在 `frontend/release/` 目录。

---

## 📄 开源协议

本项目基于 [MIT License](LICENSE) 开源。

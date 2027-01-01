[中文](README.md) · [English](README.en.md)

# LibraryDesk 连锁图书借阅系统

[知华科技 · 上海如静知华信息科技有限公司](https://www.zhuatech.cn/) · v1.0.0 · Java 21 / Spring Boot 4 / Vue 3 / MySQL 8.4

面向绘本馆、社区分馆和单位阅览室。馆员按 ISBN 编目，为每册分配独立馆码。读者在线选书，馆员可连扫借还、核对押金，并在异馆归还后按新馆址盘点。

[han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993) · 微信 zhuatech / zhuatech2

![LibraryDesk](docs/images/copies1440.png)

## 入馆与办证

![入馆与办证 · intake](docs/images/intake.png)

![入馆与办证 · cards](docs/images/cards.png)

![入馆与办证 · policy](docs/images/policy.png)

## 手机选书与配送

<img src="docs/images/reader390.png" width="230" alt="手机选书与配送 reader390"> <img src="docs/images/delivery.png" width="230" alt="手机选书与配送 delivery"> <img src="docs/images/mine.png" width="230" alt="手机选书与配送 mine">

## 连扫、交付与收书

![连扫、交付与收书 · scan](docs/images/scan.png)

![连扫、交付与收书 · loans](docs/images/loans.png)

![连扫、交付与收书 · returns](docs/images/returns.png)

## 跨馆核对与差异

![跨馆核对与差异 · difference](docs/images/difference.png)

![跨馆核对与差异 · ledger](docs/images/ledger.png)

![跨馆核对与差异 · report](docs/images/report.png)

## 馆员手机端

<img src="docs/images/copies360.png" width="230" alt="馆员手机端 copies360"> <img src="docs/images/copies-detail360.png" width="230" alt="馆员手机端 copies-detail360"> <img src="docs/images/edit360.png" width="230" alt="馆员手机端 edit360">

## 到馆与操作记录

![到馆与操作记录 · watch](docs/images/watch.png)

![到馆与操作记录 · audit](docs/images/audit.png)

## 安装与范围

需要 Docker Compose v2、BuildKit 和 Node 24.19 以上。截图使用虚构数据。独立部署初始有两家分馆和六种可调政策，书目和读者为空。

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

在[馆员入口](http://127.0.0.1:4356/admin.html)用 admin 和本机 .env 内的 ADMIN_PASSWORD 登录并改密。开卡后在独立浏览器会话打开[读者入口](http://127.0.0.1:4356/)。备份执行 `node scripts/database.js backup`。导入格式、收退规则、恢复和空库测试见[部署操作手册](docs/operations.md)。

按日、储值、十次、月、季、年六种政策共用借阅额度校验。交付开始计期，按北京时间自然日结算，运费按册计。ISBN 仅匹配本馆书库。储值使用内部账本，其他款项线下收退。到期和到馆提醒在站内查看。支持键盘式扫码输入和标签映射，未接入外部书目、微信、支付、物流、打印或 RFID 设备。

## 授权与联系

[问题反馈](https://github.com/zhuatech-han/zhuatech-librarydesk-chain/issues)请附版本、复现步骤和脱敏截图。贡献代码请附回归测试。安全问题请私下联系 [han@zhuatech.cn](mailto:han@zhuatech.cn)。

源码公开、非商业使用。软件按现状提供，使用条件及免责声明见 [LICENSE](LICENSE)，第三方版权与许可见 [Wind 资源说明](vendor/README.md)。界面设计流程参考 [unslop](https://github.com/heydamir/unslop)，Damir Sokolovsky（@heydamir），[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。

本系统由知华科技（上海如静知华信息科技有限公司）提供公开源码学习版本，主要用于个人学习、技术研究与非商业交流。未经书面授权不得商用。企业信息化建设、中小企业数字化转型、中小企业 AI 转型、私有化部署、软件外包、软件项目外包、软件实施、FDE 外包、OPC 技术支持及深度定制开发，请访问知华科技官网 <https://www.zhuatech.cn/>，或添加微信 zhuatech、zhuatech2 咨询。

**商业授权或深度定制开发请联系知华科技**

| 微信 zhuatech | 微信 zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="微信 zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="微信 zhuatech2"> |

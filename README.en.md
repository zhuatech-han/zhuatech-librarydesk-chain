[中文](README.md) · [English](README.en.md)

# LibraryDesk · Multi-branch library circulation

[知华科技 · 上海如静知华信息科技有限公司](https://www.zhuatech.cn/) · v1.0.0 · Java 21 / Spring Boot 4 / Vue 3 / MySQL 8.4

Track each physical copy from intake through return. Readers can select a branch, request delivery and renew a loan. Librarians scan batches, review fees and compare shelf counts by accession code. The interface is in Chinese.

[han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993) · 微信 zhuatech / zhuatech2

![LibraryDesk](docs/images/copies1440.png)

## Intake and membership

![Intake and membership · intake](docs/images/intake.png)

![Intake and membership · cards](docs/images/cards.png)

![Intake and membership · policy](docs/images/policy.png)

## Reader selection and delivery

<img src="docs/images/reader390.png" width="230" alt="Reader selection and delivery reader390"> <img src="docs/images/delivery.png" width="230" alt="Reader selection and delivery delivery"> <img src="docs/images/mine.png" width="230" alt="Reader selection and delivery mine">

## Batch circulation and handover

![Batch circulation and handover · scan](docs/images/scan.png)

![Batch circulation and handover · loans](docs/images/loans.png)

![Batch circulation and handover · returns](docs/images/returns.png)

## Reconciliation by branch

![Reconciliation by branch · difference](docs/images/difference.png)

![Reconciliation by branch · ledger](docs/images/ledger.png)

![Reconciliation by branch · report](docs/images/report.png)

## Mobile desk

<img src="docs/images/copies360.png" width="230" alt="Mobile desk copies360"> <img src="docs/images/copies-detail360.png" width="230" alt="Mobile desk copies-detail360"> <img src="docs/images/edit360.png" width="230" alt="Mobile desk edit360">

## Availability and audit

![Availability and audit · watch](docs/images/watch.png)

![Availability and audit · audit](docs/images/audit.png)

## Installation and scope

Use Docker Compose v2, BuildKit and Node 24.19+. The screenshots contain fictional data. Each deployment starts with two branches, six editable policies and an empty catalogue.

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

Sign in at [Staff](http://127.0.0.1:4356/admin.html) as admin with ADMIN_PASSWORD from the private .env file. Change it immediately. Issue a card and use a separate browser session for the [reader portal](http://127.0.0.1:4356/). Back up with `node scripts/database.js backup`. See the [Chinese operating guide](docs/operations.md) for TSV fields, billing, recovery and tests.

The system matches ISBN-13 against its local catalogue. Each item is reserved independently. Delivery fees apply per copy. Prepaid balances are internal, other payments are recorded manually. Due dates use Shanghai calendar days. Availability and due reminders are viewed in the app. Keyboard input and tag mapping are supported. External metadata, WeChat, payments, carrier services, printers and physical RFID devices are outside this build.

## Support and terms

Include versions, steps and sanitized screenshots in [issues](https://github.com/zhuatech-han/zhuatech-librarydesk-chain/issues). Include regression tests with contributions. Report security concerns privately to [han@zhuatech.cn](mailto:han@zhuatech.cn).

The source is available for personal study, technical research and non-commercial exchange. Commercial use, enterprise deployment and custom development require prior written authorization. Provided as is without warranty under the [ZhuaTech Non-Commercial Source License](LICENSE). [Third-party terms](vendor/README.md) remain in effect. Design process adapted from [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).


| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |

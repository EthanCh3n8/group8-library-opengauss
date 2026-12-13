# 第8组图书借阅管理系统

[直接打开在线演示](https://ethanch3n8.github.io/group8-library-opengauss/)

公开演示与完整数据库项目采用相同界面，但运行方式不同。

## 在线演示（docs）

GitHub Pages 发布 `main` 分支的 `/docs` 文件夹后即可访问。演示支持图书管理、读者管理、借阅、归还、库存调整和日志查询；数据只保存在每位访问者的浏览器中，不连接课程虚拟机，不会在访问者之间共享。页面会明确显示“演示模式 · 本地数据”。不要录入真实个人信息。

## 完整后端（backend）

Java 8+、JDBC、openGauss 6.0.2，4张关系表，借还使用事务和行锁。已在课程虚拟机实际执行正常借还、唯一性、重复归还、库存限制及最后一本书竞争测试。公开演示页不代表数据库事务或并发测试。

1. 准备独立的空 openGauss 应用库，执行 `backend/schema.sql`。
2. 建立具有必要表及序列权限的普通应用账号。
3. 从 openGauss 官方渠道取得相应 JDBC 驱动，放置为 `backend/driver.jar`。
4. 在 backend 目录编译：

```sh
mkdir -p classes
javac -encoding UTF-8 -d classes LibraryStore.java LibraryServer.java
jar cfe library.jar LibraryServer -C classes .
```

5. 根据 `app.env.example` 设置真实环境变量，运行：

```sh
java -cp library.jar:driver.jar LibraryServer
```

公网部署完整版本还需受管理的应用服务器与数据库网络，并补充登录和权限控制。本项目的课程版没有账号认证，不应直接暴露课程虚拟机或真实数据。

## 小组分工

陈颢一茗：数据库设计及借还事务；鲍福祥：Java后端与JDBC接口；史林沣：前端、集成与部署。此处为约定的模块分工。

公开仓库不包含数据库口令、服务器登录信息、课程安装介质、备份文件或第三方驱动二进制。

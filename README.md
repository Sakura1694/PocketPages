# PocketPages · 分页背包

<img src="source/resources/logo.png" alt="PocketPages Logo" width="88" align="right" />

给原版背包增加可翻页的储物空间。用中文、拼音或首字母跨页查找物品，按分类整理，也可以把带特定附魔和词条的装备绑定到指定页。

**[下载 PocketPages-3.1.3.jar](https://github.com/Sakura1694/PocketPages/raw/9e4743edf9b7d80ac33e0997edc5133bf45fd348/PocketPages-3.1.3.jar)** · [版本页](https://github.com/Sakura1694/PocketPages/releases/tag/v3.1.3) · [使用指南](GUIDE.md) · [更新记录](CHANGELOG.md) · [开发与测试](CONTRIBUTING.md)

Minecraft Java 1.20.1 · Forge 47.3.0 · Java 17

## 3.1.4 开发版

「整理全部页」按每个目标页自己的规则和行列布局排列。储物容器的排序偏好独立保存。上方链接为正式版，开发版请在 [Actions](https://github.com/Sakura1694/PocketPages/actions) 下载对应的构建或从 source 编译。联机请同步更新两端。

## 安装与升级

1. 停服并退出游戏，备份世界、玩家数据、配置和旧 JAR。
2. 下载上面的 JAR，移出同名旧版，客户端和服务器的 `mods` 目录各放一份。保留原配置。
3. 用存档副本测试后再更新正式世界。回退时同时还原旧 JAR 和对应存档。

若下载出现 404，请先用有权限的账号登录 GitHub，再打开[文件页](https://github.com/Sakura1694/PocketPages/blob/9e4743edf9b7d80ac33e0997edc5133bf45fd348/PocketPages-3.1.3.jar)，点击 **Download raw file**。版本页里的 Source code 是源码存档。

## 第一次使用

按 **E** 打开背包，在底部工具栏翻页。

| 操作 | 方法 |
| --- | --- |
| 展开当前页 | 空手右键页码 |
| 把手上物品存入当页 | 拿起物品，左键页码 |
| 自定义底栏 | 三个点 → 界面布局 → 自定义快捷栏 |
| 调整拾取规则 | Alt + P |
| 查看异常物品 | `/pocketpages inspect` |

## 3.1.3 使用提醒

- 旧存档升级后先检查末尾的恢复页。缺少模组时保留异常条目，装回对应模组后重新登录。
- 跨页绑定默认区分附魔和词条。仅当次选择按物品 ID 匹配时才放宽范围。
- 可与 [WorldSculpt](https://github.com/Sakura1694/WorldSculpt/releases) 联用。锁定格与冻结页不参与自动扣料。接口保持 [API v1](POCKETPAGES_API.md)，网络协议 32。

已完成构建回归和 Forge 专用服务端加载检查。实际联机与其他背包界面的兼容性仍需在目标整合包中验证。

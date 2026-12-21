# Animeko 增强分支

`enhanced` 从 [上游主分支的 240f7ae](https://github.com/open-ani/animeko/commit/240f7aeb38bfa08f9169212837f10fe464dc1149) 开始维护。这里发布的是源码。安装包和上游版本号请以各自的发布记录为准。

## 功能差异

| 模块 | 行为与限制 |
| --- | --- |
| 自动选源 | 首选线路先尝试 200 毫秒。若提前失败，立即尝试候选线路。仅对明确支持并发的解析器启用，同时最多三路，成功后取消其余任务。测速和解析可能产生额外请求。 |
| 选集 | 按标题和集号核对候选。部分特别篇有按条目和来源限定的规则，遇到同名、缺集或顺序变化时请核对手动选集结果。 |
| 搜索与推荐 | 输入停顿 300 毫秒后请求建议，替换查询会取消旧请求。播放页只展示能在应用内打开的推荐条目，因此也会隐藏普通外链。 |
| 下载 | 失败的 HTTP 任务支持用户主动重试。分片默认最多尝试五次。若服务端要求等待超过 30 秒，结束自动重试。 |
| 播放与弹幕 | 复用标题匹配结果和 HLS 连续链。读到完整视频时间戳后提前结束探测。回填有序弹幕时复用输入顺序。 |
| iOS | 视频增强模式复用纹理，暂停时降低渲染频率，转入后台时释放纹理。 |

## 提交给上游的独立改动

- [#3787 标题匹配的内存分配](https://github.com/open-ani/animeko/pull/3787)
- [#3788 HLS 时间戳连续性检测](https://github.com/open-ani/animeko/pull/3788)
- [#3789 固定弹幕的过期边界](https://github.com/open-ani/animeko/pull/3789)
- [#3790 恢复下载时的错误状态](https://github.com/open-ani/animeko/pull/3790)

## 同步与验证

保留 `main` 用于跟踪上游。同步前在临时分支合并上游变更，对照上述 PR 检查重叠的实现，测试通过后再更新 `enhanced`。提交给上游的新分支从最新的上游 `main` 创建，避免带入个人版差异。

参照[开发环境](docs/contributing/setup.md)和[测试说明](docs/contributing/testing.md)配置项目。可按模块运行以下回归测试。

```sh
./gradlew :utils:http-downloader:desktopTest
./gradlew :danmaku:danmaku-ui:desktopTest --tests '*FixedDanmakuTrackTest' --tests '*DanmakuRepopulatorTest'
./gradlew :app:shared:app-data:desktopTest --tests '*StringMatcherTest' --tests '*HlsPtsContinuityTest' --tests '*WebResolutionRaceTest'
./gradlew :app:shared:ui-exploration:desktopTest --tests '*SearchPageSearchBarTest'
```

macOS 上还可以运行 `./gradlew :app:ios:testVideoEnhancementGeometry`。发布 iOS 构建前应在真机验证切集、手动换源、下载恢复、拖动进度、后台切换和视频增强。算法微基准的耗时不能直接换算成端到端播放速度。

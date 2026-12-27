<img width="1220" height="2501" alt="node-speed-screenshot2" src="https://github.com/user-attachments/assets/85aa3697-4586-45a6-91d9-2b123cdfa2ae" />
<img width="1220" height="2500" alt="node-speed-screenshot1" src="https://github.com/user-attachments/assets/c801d1d3-04d2-4b5d-aa32-00ac82045388" />
# 节点测速

**连上节点测真实速度，粘贴一堆节点测延迟挑最快。**

一个安卓小工具，专门给自建节点、机场用户测速选节点：

- 这个节点到底跑多快？下载、上传、延迟、抖动一次测清
- 一堆节点哪个最快？批量测延迟自动排序
- 出口在哪个地区？打开就显示

## 功能

### ① 当前连接测速
先连上 VPN / 节点，点「开始测速」：

- **下载速度**：Cloudflare 测速端点 4 连接并行下载，速度仪表盘大圆环动画 + 实时曲线
- **上传速度**：3 连接并行上传
- **延迟与抖动**：多次 HTTPS 请求计时
- **出口地区**：显示当前出口国家/城市/运营商，开着节点显示的就是节点出口

### ② 节点批量测延迟
粘贴多行节点链接（hysteria2 / hy2、Shadowsocks、VLESS、Trojan、VMess）或整段 Clash YAML 配置（也支持 base64 订阅文本），点「开始测延迟」：

- 逐个 TCP 连接测延迟，通/不通色标，自动排序最快排最前
- 点任意一行复制该节点链接；一键复制最快节点
- UDP 节点（hy2 等）为 TCP 探测，仅供参考，界面有标注
- 节点链接只在本机处理，不上传、不写日志

### ③ 历史记录
保存最近 20 次测速结果（时间、下载/上传、延迟、出口地区），可一键清空。

界面：渐变头部、速度仪表盘、实时曲线、圆角卡片、按钮回弹、深色模式自动适配。v1.0.1 起「开始测速」固定在屏幕底部始终可见，仪表盘按屏幕高度自适应，长屏/大字体下不再被顶出屏幕。v1.0.2 底部加「更多工具请去作者主页 github.com/xiaokeaiagent」，点击打开作者主页。

## 下载

进 [Releases](../../releases/latest) 下载 `NodeSpeed-v1.0.2.apk` 安装即可。安卓 9.0（API 28）及以上。

## 说明

- 测速走 Cloudflare 公开测速端点（speed.cloudflare.com），结果受节点线路、时段、测速服务器距离影响，仅供选节点参考
- 批量测延迟测的是到节点服务器的 TCP 连接时间，不等于连上后的真实速度；真实速度请连上节点用 ① 测
- 纯本地工具，无账号、无统计

## 源码构建

需要 JDK 17 与 Android SDK（build-tools 34）。设置签名密码后运行：

```bash
KEYSTORE_PASSWORD=你的密码 bash build.sh
```

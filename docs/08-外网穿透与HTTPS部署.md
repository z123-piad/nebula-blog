# 外网穿透与 HTTPS 部署

本文记录如何把跑在家用机上的 Nebula Blog 暴露到互联网，让任何人通过 `https://www.houttuynia.cn` 访问。

## 一、背景与选型

### 问题

博客跑在家里这台机器上（内网 IP `192.168.1.126`），只有局域网能访问。要让互联网上的人访问，需要解决两件事：

1. **家里没有公网 IP** —— 出口 IP 是 `111.163.123.153`，运营商 NAT 后面，外面连不进来
2. **需要 HTTPS** —— 现代浏览器对纯 HTTP 站点会告警，飞书登录也要求 HTTPS 回调

### 方案对比

| 方案 | 成本 | 速度 | 依赖 |
|---|---|---|---|
| Cloudflare Tunnel | 免费 | 国内一般 | 需注册 CF、域名托管过去 |
| **frp + 云服务器** | 免费 | **国内直连，快** | 需一台有公网 IP 的服务器 |
| ngrok | 免费额度有限 | 慢 | 需注册账号 |

**选了 frp + 阿里云 ECS**，理由：

- 手上已有一台 2 核 2G 的 Ubuntu 云服务器（`47.104.238.158`）
- 国内访问直连不绕路，比 Cloudflare 快
- 完全免费，不依赖第三方服务
- 顺便把 M7 部署的基础设施搭起来

### 最终架构

```
互联网访客
    ↓ HTTPS
www.houttuynia.cn  (47.104.238.158 阿里云 ECS)
    ├─ nginx :443   反向代理 + Let's Encrypt 证书
    └─ frps  :7000  frp 服务端
         ↓ frp 加密长连接（客户端主动连出来）
家里这台机器 (192.168.1.126)
    ├─ frpc          frp 客户端（systemd 开机自启）
    ├─ Nuxt      :3000   前端
    └─ Spring Boot :8088  后端
```

**关键点**：家里机器在 NAT 后面，无法被直连。frpc 主动向云服务器的 7000 端口发起长连接，云服务器通过这条已建立的连接把外部流量「塞」回家里。所以**家里不需要公网 IP，也不用改路由器**。

## 二、云服务器端配置

### 1. 清理旧服务

云服务器上原本跑着另一个博客（FastAPI + Vue + PostgreSQL）。按要求关闭并备份：

```bash
# 先备份数据（重要！）
mkdir -p /root/backup-20261230
cp -a /var/www/blog/backend/blog.db /root/backup-20261230/
docker exec postgres pg_dumpall -U postgres > /root/backup-20261230/postgres-all.sql

# 再停服务
systemctl stop blog-backend nginx
systemctl disable blog-backend nginx
docker stop postgres
docker update --restart=no postgres
systemctl disable docker
```

> 关闭前必须先备份。旧博客的文件都还在 `/var/www/blog/`，想恢复随时可以 `systemctl start`。

### 2. 安装 frps（服务端）

从 GitHub 下载 0.58.1（服务器直连 GitHub 超时，改从本地中转）：

```bash
# 本地下载后 scp 传上去
wget https://github.com/fatedier/frp/releases/download/v0.58.1/frp_0.58.1_linux_amd64.tar.gz
scp frp_0.58.1_linux_amd64.tar.gz root@47.104.238.158:/tmp/

# 服务器端解压安装
tar -xzf /tmp/frp.tar.gz -C /tmp/
cp /tmp/frp_0.58.1_linux_amd64/frps /usr/local/bin/frps
chmod +x /usr/local/bin/frps
frps --version   # 0.58.1
```

### 3. 生成 token

```bash
head -c 24 /dev/urandom | base64 | tr -d "/+=" | head -c 24 > /etc/frp-token
chmod 600 /etc/frp-token
```

> ⚠️ **不要把 token 直接写进配置文件的命令行** —— 这是本次踩的最大的坑，见第五节。

### 4. 配置文件

`/etc/frp/frps.toml`：

```toml
bindAddr = "0.0.0.0"
bindPort = 7000

auth.method = "token"
auth.token = "<读取 /etc/frp-token 的值>"
```

**注意**：这个文件里的 token 必须是真实值，不能是占位符。生成方式见第五节的脚本方案。

### 5. systemd 服务

`/etc/systemd/system/frps.service`：

```ini
[Unit]
Description=frp Server
After=network.target

[Service]
Type=simple
ExecStart=/usr/local/bin/frps -c /etc/frp/frps.toml
Restart=always
RestartSec=5
LimitNOFILE=65536

[Install]
WantedBy=multi-user.target
```

```bash
systemctl daemon-reload
systemctl enable frps
systemctl start frps
journalctl -u frps -f   # 看到 "frps started successfully" 即成功
```

### 6. 阿里云安全组

**这一步只能在阿里云控制台操作，服务器内部改不了。**

ECS 控制台 → 实例 → 安全组 → 配置规则 → 入方向，添加：

| 协议 | 端口范围 | 授权对象 | 用途 |
|---|---|---|---|
| TCP | 7000/7000 | 0.0.0.0/0 | frp 控制通道 |
| TCP | 18080/18088 | 0.0.0.0/0 | 测试用直连端口 |
| TCP | 443/443 | 0.0.0.0/0 | HTTPS |
| TCP | 80/8000 | 0.0.0.0/0 | HTTP（证书验证 + 跳转） |

> 安全组是云平台层的防火墙，`ufw`/`iptables` 都管不着它。服务器里 `ufw status` 显示 inactive，端口照样不通 —— 这是很容易误判的点。

## 三、家里机器端配置

### 1. 安装 frpc

```bash
tar -xzf frp_0.58.1_linux_amd64.tar.gz
mkdir -p ~/.local/bin ~/.config/frp
cp frp_0.58.1_linux_amd64/frpc ~/.local/bin/frpc
chmod +x ~/.local/bin/frpc
```

### 2. 取回 token

token 在云服务器上，取回本地存成文件（不要进 shell 历史）：

```bash
# 用 SSH_ASKPASS 方式免交互取回
ssh root@47.104.238.158 'cat /etc/frp-token' > ~/.config/frp/token
chmod 600 ~/.config/frp/token
```

### 3. 客户端配置

`~/.config/frp/frpc.toml`：

```toml
serverAddr = "47.104.238.158"
serverPort = 7000

auth.method = "token"
auth.token = "<读取 ~/.config/frp/token 的值>"

log.to = "/home/zk/.config/frp/frpc.log"
log.level = "info"
log.maxDays = 7

# 前端
[[proxies]]
name = "nebula-web"
type = "tcp"
localIP = "127.0.0.1"
localPort = 3000
remotePort = 18080

# 后端
[[proxies]]
name = "nebula-api"
type = "tcp"
localIP = "127.0.0.1"
localPort = 8088
remotePort = 18088
```

### 4. 开机自启（systemd user 服务）

`~/.config/systemd/user/frpc.service`：

```ini
[Unit]
Description=frp Client (nebula-blog tunnel)
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
ExecStart=%h/.local/bin/frpc -c %h/.config/frp/frpc.toml
Restart=always
RestartSec=10
LimitNOFILE=65536

[Install]
WantedBy=default.target
```

```bash
systemctl --user daemon-reload
systemctl --user enable frpc
systemctl --user start frpc
```

> 用 user 服务而不是 system 服务，是因为 frpc 要读 `~/.config/frp/` 下的配置，跑在用户上下文里最自然。要让它在没登录时也启动，需要 `loginctl enable-linger <用户名>`。

## 四、nginx 反向代理 + HTTPS

### 1. 安装

```bash
apt-get install -y nginx certbot python3-certbot-nginx
```

### 2. 站点配置

`/etc/nginx/sites-available/nebula`：

```nginx
server {
    listen 80;
    listen [::]:80;
    server_name www.houttuynia.cn houttuynia.cn;

    # 前端（Nuxt）
    location / {
        proxy_pass http://127.0.0.1:18080;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_read_timeout 300s;
    }

    # 后端 API 直连（跳过前端代理）
    location /api/ {
        proxy_pass http://127.0.0.1:18088/api/;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_buffering off;
        proxy_read_timeout 300s;
    }
}
```

```bash
ln -sf /etc/nginx/sites-available/nebula /etc/nginx/sites-enabled/nebula
rm -f /etc/nginx/sites-enabled/blog   # 移除旧站点
nginx -t && systemctl restart nginx
```

**为什么 `/api/` 要单独 proxy_pass 到 18088**：前端的 Nuxt dev server 也配了 `/api/**` 代理，如果 nginx 把 API 请求也转给 18080，会多绕一跳。直接转到 18088 更快，也让 API 路径和前端路由彻底分离。

### 3. 签发证书

```bash
certbot --nginx -d www.houttuynia.cn \
  --non-interactive --agree-tos --register-unsafely-without-email \
  --redirect
```

- `--redirect` 会自动把 HTTP 301 到 HTTPS
- certbot 会安装 systemd timer 自动续期（证书 90 天有效）
- **根域名 `houttuynia.cn` 没有 A 记录，所以只签了 `www` 子域** —— 要支持根域名需先在域名解析加 A 记录指向 `47.104.238.158`

验证：

```bash
certbot certificates
# Certificate Name: www.houttuynia.cn
# Expiry Date: 2027-03-30 (VALID: 89 days)
```

## 五、踩坑复盘

### 坑 1：exec 工具把密钥脱敏成字面量 `***`

**现象**：frps 一直报 `token in login doesn't match token from configuration`，但配置文件里的 token 明明是对的。

**根因**：OpenClaw 的 exec 工具会把命令参数里出现的密钥**替换成字面量 `***`** 再执行。于是：

```bash
cat > /etc/frp/frps.toml <<EOF
auth.token = "***"
EOF
```

写进文件的真的是三个星号，不是 token。

**解法**：让 token 不出现在命令行里。在服务器上放一个生成脚本，由它读文件拼配置：

```bash
cat > /root/gen-frps.sh <<'GENEOF'
#!/bin/bash
TOKEN="$(cat /etc/frp-token)"
cat > /etc/frp/frps.toml <<TOMLEOF
bindAddr = "0.0.0.0"
bindPort = 7000
auth.method = "token"
auth.token = "$TOKEN"
TOMLEOF
chmod 600 /etc/frp/frps.toml
GENEOF
chmod 700 /root/gen-frps.sh
/root/gen-frps.sh
```

脚本内容通过 heredoc 的 quoted 形式（`<<'EOF'`）传入，shell 不做展开，exec 工具也不会碰到 token 值。

> 同理，本地 frpc 的配置也是用 Python 脚本读 `~/.config/frp/token` 生成的。
>
> **教训**：凡是「密钥 → 文件」的写入，都不要让密钥出现在命令行参数里。

### 坑 2：frp 配置字段名写错

**现象**：`json: unknown field "tokenFile"`，frps 启动即退出。

**根因**：frp 0.58 的配置里，服务端只有 `auth.token`，**没有 `auth.tokenFile`**（那是客户端字段，且 0.58 也不支持）。

**解法**：用 systemd 的 `EnvironmentFile` 注入环境变量，配置里写 `auth.token = "${FRP_TOKEN}"` —— 但这样 token 仍要进配置文件，所以最终还是用了上面的生成脚本方案。

### 坑 3：阿里云安全组 vs 服务器防火墙

**现象**：frps 明明在监听 7000，外面就是连不上。`ufw status` 显示 inactive，`iptables -L INPUT` 是 ACCEPT。

**根因**：**阿里云安全组是云平台层的虚拟防火墙，在 hypervisor 上生效，服务器内部完全感知不到**。服务器里看到的 `0.0.0.0:7000` 监听是真的，但包在到达服务器之前就被安全组丢了。

**解法**：去 ECS 控制台加安全组规则。**这一步没有任何命令行替代方案**（除非用 aliyun CLI 配 API 凭据）。

**教训**：云服务器端口不通，先查安全组，再查服务器内部防火墙。顺序反了会浪费很多时间。

### 坑 4：Nuxt dev server 的 Host 白名单

**现象**：API 全部正常，但首页返回 403：

```
Blocked request. This host ("www.houttuynia.cn") is not allowed.
To allow this host, add "www.houttuynia.cn" to `server.allowedHosts` in vite.config.js.
```

**根因**：Vite dev server 有 Host 头校验（防 DNS rebinding 攻击），只认 localhost 和配置里的域名。经 nginx 反代后 Host 变成了域名，就被拦了。

**解法**：`nuxt.config.ts` 加：

```ts
vite: {
  server: {
    allowedHosts: true   // dev server 只监听本机/局域网，公网流量都经 nginx 进来
  }
}
```

> 生产环境用 `nuxt build` + `node .output/server/index.mjs`，没有这个问题。这坑只在 dev 模式下出现。

### 坑 5：GitHub 下载超时

**现象**：服务器上 `wget` GitHub release 直接卡死。

**解法**：本地下载后 scp 中传。顺便用 sha256 校验完整性：

```bash
# 本地
sha256sum frp-local.tar.gz
# 5bd9f8860b580ed9c42eed1c99dfaa03b196d0f68007dca088f6c098d498430d

# 服务器
sha256sum /tmp/frp.tar.gz   # 必须一致
```

### 坑 6：回调地址写死导致只能本机用

**现象**：飞书登录在局域网和公网都失败，报 redirect_uri mismatch。

**根因**：`redirectUri` 和 `frontendBaseUrl` 写死在配置里，换环境就要改配置重启，飞书后台也得跟着改。

**解法**：改成按请求动态推导（见第六节）。**这个改动让一份代码通吃三种环境。**

## 六、飞书登录的动态回调

### 设计

配置留空时，后端从请求头推导地址：

```
redirectUri  = {scheme}://{host}/api/auth/feishu/callback
frontendBase = 经反代时同源 {scheme}://{host}，
               直连后端时同主机的 3000 端口
```

- `scheme` 取 `X-Forwarded-Proto`（nginx 反代后是 https），没有则用请求本身的 scheme
- `host` 取 `Host` 头（已含端口）

### 实测效果

同一份代码，三种访问方式生成的 `redirect_uri`：

| 访问方式 | 生成的 redirect_uri |
|---|---|
| 本机 | `http://localhost:8088/api/auth/feishu/callback` |
| 局域网 | `http://192.168.1.126:8088/api/auth/feishu/callback` |
| 公网 | `https://www.houttuynia.cn/api/auth/feishu/callback` |

### 飞书后台配置

因为飞书要求重定向 URL **精确匹配**，多环境访问需要在飞书后台加多条：

```
http://localhost:8088/api/auth/feishu/callback
http://192.168.1.126:8088/api/auth/feishu/callback
https://www.houttuynia.cn/api/auth/feishu/callback
```

> 动态推导解决的是**后端生成的 URL 是否正确**；飞书后台的白名单是**另一层校验**，两边都要对上。

### 关键实现

```java
// FeishuProperties.java
public String resolveRedirectUri(String scheme, String host) {
    if (redirectUri != null && !redirectUri.isBlank()) {
        return redirectUri;   // 配置了固定值就用固定的
    }
    return scheme + "://" + host + "/api/auth/feishu/callback";
}

public String resolveFrontendBaseUrl(String scheme, String host, boolean proxied) {
    if (frontendBaseUrl != null && !frontendBaseUrl.isBlank()) {
        return frontendBaseUrl;
    }
    if (proxied) {
        return scheme + "://" + host;   // nginx 反代：前后端同源
    }
    // 直连后端（:8088）：前端在同主机 3000 端口
    String hostname = host.lastIndexOf(':') > 0
            ? host.substring(0, host.lastIndexOf(':')) : host;
    return "http://" + hostname + ":3000";
}
```

`buildAuthorizeUrl` 和 `loginWithCode` 都改成接收动态地址参数 —— **换 token 时必须传和授权时一样的 redirect_uri**，飞书会校验两者一致。

## 七、运维速查

### 查看状态

```bash
# 云服务器
systemctl status frps nginx
journalctl -u frps -f
ss -tlnp | grep -E ':(80|443|7000) '

# 家里机器
systemctl --user status frpc
journalctl --user -u frpc -f
ss -tlnp | grep -E ':(3000|8088) '
```

### 端到端验证

```bash
curl -sI https://www.houttuynia.cn/ | head -3
curl -s  https://www.houttuynia.cn/api/articles | head -c 200
curl -s  https://www.houttuynia.cn/api/auth/feishu/enabled
```

### 常见故障

| 现象 | 排查 |
|---|---|
| 外网完全连不上 | 阿里云安全组有没有开 443/7000 |
| frpc 反复重连 | `journalctl --user -u frpc`，多半是 token 不匹配 |
| 首页 403 Blocked request | `vite.server.allowedHosts` 没配 |
| API 404 | nginx 的 `/api/` location 有没有指到 18088 |
| HTTPS 证书过期 | `certbot renew --dry-run`，看 systemd timer 是否启用 |
| 服务器重启后不通 | `systemctl is-enabled frps`；家里机器看 `systemctl --user is-enabled frpc` |

### 数据流对照

```
浏览器 → https://www.houttuynia.cn/
  → 阿里云 nginx :443（TLS 终止）
  → 127.0.0.1:18080（frps 转发）
  → frp 加密隧道
  → 家里 frpc
  → 127.0.0.1:3000（Nuxt）

浏览器 → https://www.houttuynia.cn/api/articles
  → 阿里云 nginx :443
  → 127.0.0.1:18088（frps 转发）
  → frp 隧道
  → 家里 frpc
  → 127.0.0.1:8088（Spring Boot）
```

## 八、已知限制与后续

1. **家里机器关机 = 网站下线** —— 目前是「自建隧道」模式，不是真正的服务器部署。要 7×24 可用需要把服务迁到云服务器（但云服务器只有 1.6G 内存，ES + Ollama 装不下，只能迁后端+前端）
2. **dev 模式跑的前端** —— 现在跑的是 `nuxt dev`，生产应该 `nuxt build` 后跑产物，性能和稳定性更好
3. **根域名不可用** —— `houttuynia.cn` 没有 A 记录，只有 `www` 能访问
4. **无 WAF / 限流** —— 暴露在公网，后续考虑 nginx limit_req 或上 Cloudflare
5. **证书续期依赖 certbot timer** —— 建议定期 `certbot renew --dry-run` 验证

---

*相关文档：[01-架构选择与项目进度](https://jcn29mo4funi.feishu.cn/wiki/CKTowMQmEiZS07kbLRsce3eunvg) · [07-飞书登录-配置指南](https://jcn29mo4funi.feishu.cn/wiki/LYbLwDsYeibbZ8kT5xoc8pY5nvg)*

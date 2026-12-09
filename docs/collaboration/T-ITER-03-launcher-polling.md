# 任务书 T-ITER-03 · 演示启动脚本改为轮询等待服务就绪

> **发给**：项目队友（后续迭代的实际参与者）
> **性质**：这是一份**任务书，不是成品**。请自己动手改、自己验证、用自己的账号提交。
> **编制日期**：2026-12-09 ｜ **归属仓库**：`xiaomei123ma/easy-stock`（公开，默认分支 `master`）

---

## 一、项目背景（你没看过之前的对话，这些够了）

「存易通 EasyStock」是成都东软学院《Web 前端开发》期末作业：小微企业进销存管理系统，Vue 3 + Spring Boot + MySQL，前后端分离。系统 M1–M9 已全部实现，仓库里有完整的设计文档、用户手册和 16 页答辩 PPT。

演示时双击项目根目录的 `启动演示.bat`，它会拉起两个窗口（后端 8080、前端 5173，真后端模式），延时后检查端口、打开浏览器。`T-ITER-01`（PR #1）已完成并合并，把 `_start_backend.bat` / `start-demo.sh` 的本机私有路径改成了可移植探测；`T-ITER-02`（PR #2）已完成并合并，新增了用户手册逐页复走记录。

## 二、任务目标

把 `启动演示.bat` 里**固定等 15 秒再检查端口**的做法，改成**轮询等待 8080 / 5173 都真正监听**后再继续：服务就绪就立刻放行，超过上限仍未就绪则给出清楚的 FAIL 提示且不打开浏览器。

## 三、为什么安排这件事

- 冷启动 `mvn spring-boot:run` 需要解析依赖、编译、起 Spring 上下文，通常要 10–30 秒。当前脚本固定等约 15 秒就检查，后端还在启动时会被判成 `[FAIL] Backend 8080 NOT listening`，**看起来像真故障，其实只是没等够**，答辩现场很容易误判。
- 这个改动你此前在 PR #1 里做过，但因超出 `T-ITER-01` 的范围（那份任务书只允许改两个子脚本）已按 review 撤回（`4ea0365`）。**本任务书就是给它一个独立、合规的范围**，请按下面的边界重新实现。

## 四、现状（已只读核准，按行号定位；当前 master 为原样）

| 文件 | 行号 | 现状 | 是否在本任务范围 |
|---|---|---|---|
| `启动演示.bat` | 12 | `echo [3/3] Browser opens in ~15 seconds` | ✅ 可改（与等待时机直接相关） |
| `启动演示.bat` | 20–21 | `REM use ping for a ~15s delay...` + `ping -n 16 127.0.0.1 >nul 2>&1` | ✅ **要改成轮询** |
| `启动演示.bat` | 23–27 | `echo Checking services ...` + 两次 `netstat` 检查 + OK / FAIL 输出 | ✅ 可调整 |
| `启动演示.bat` | 30 | `start "" "http://localhost:5173"` | ⚠️ 保留，但只在 5173 就绪时执行 |
| `启动演示.bat` | 17–18 | 两个 `start "..." cmd /k "%~dp0_...bat"` 调度子脚本 | ❌ **逐字不要改** |
| `启动演示.bat` | 33 | `echo Login page: click the demo-account fill button.` | ❌ **保持原样，一个字都不要改** |
| `_start_backend.bat` / `_start_frontend.bat` / `start-demo.sh` | 全文 | T-ITER-01 已交付并合并 | ❌ **不要改** |

> **第 33 行为什么锁死**：preview 构建下 `.env.production` 设了 `VITE_DEMO_ACCOUNT_ENABLED=false`，登录页确实不渲染「一键填充演示账号」按钮，这一句提示与手册 Q15 存在已知差异。这是**负责人尚未裁定的独立问题**，不在本任务范围。请把这个发现写进 PR 描述里提一句，**不要在本任务里改提示语、不要加解释段落、不要建议改用 `npm run dev`**。

## 五、硬性约束（护栏，违反要打回）

1. **只允许改 `启动演示.bat` 一个文件**，不新增、不删除任何文件。
2. **禁止修改**：`_start_backend.bat`、`_start_frontend.bat`、`start-demo.sh`、`easy-stock-web/src/**`、`easy-stock-server/src/**`、`easy-stock-web/mock/**`、`vite.config.ts`、`docs/**`（含 README）、`*.sql`、答辩 PPT。
3. 不得新增 / 删除页面、接口、数据库表，不得改动任何已冻结的决策口径。
4. **所有启动命令一律保持原样**：两个 `start` 调度行、`%~dp0` 相对定位、端口 5173 / 8080、`VITE_USE_MOCK=false`、Windows 侧 `npm run preview` / sh 侧 `npm run dev` 的分工，全部不动。后端 CORS 白名单只放行 `localhost:5173` / `127.0.0.1:5173` / 4173，换端口会 403。
5. **`.bat` 保持纯 ASCII**：历史上中文提示在 cmd 下乱码过，脚本内提示语一律英文；**不得调用 `timeout.exe`**（本机不可靠），轮询间隔仍用 `ping` 系列延时，不引入 PowerShell / 第三方工具。
6. 等待上限要可由外部环境变量覆盖（例如 `ES_WAIT_LIMIT=<秒>`），并有合理默认值；超时后必须给出可读提示，不能无限循环。
7. 改了 `src/` 或 `vite.config.ts` 才需要 `npm run build`；本任务**不需要**重新构建，`dist/` 不受影响。
8. 第 33 行提示语保持原样（见第四节）。**这是本任务最容易越界的一处。**

## 六、验收标准（每条都要能判定）

| # | 判定条件 |
|---|---|
| C1 | `git diff --stat` 只涉及 `启动演示.bat` **一个文件** |
| C2 | 不再使用单次固定 `ping -n 16` 作为唯一等待；改为循环检查 8080 与 5173 是否 `LISTENING`，两者都就绪才继续 |
| C3 | 有等待上限（默认合理、可由环境变量覆盖）；超时未就绪时打印可读的 FAIL 提示并**不打开浏览器**；就绪时立即放行 |
| C4 | 脚本保持纯 ASCII、不调用 `timeout.exe`、轮询间隔沿用 `ping`；`setlocal` 等必要开关可以调整 |
| C5 | 第 17–18 行两个 `start` 调度行与改动前**逐字一致**；`git diff` 中不出现 `npm run`、`VITE_`、`start "EasyStock`、`demo-account`、`fill button` 这些行的增删 |
| C6 | **第 33 行 `echo Login page: click the demo-account fill button.` 保持原样**；脚本里不新增任何关于 `VITE_DEMO_ACCOUNT_ENABLED` / `npm run dev` / 一键填充按钮的说明 |
| C7 | 在负责人本机双击 `启动演示.bat`，后端 8080 与前端 5173 都能监听、浏览器在就绪后打开；`cmd` 下无乱码 |

> C7 若因没有可演示环境而**无法实测**，就在 PR 里如实写「未验证 + 原因」，不要写通过。这条比结果更重要。
> 另外请**单独验证一次超时分支**（可临时把 `ES_WAIT_LIMIT` 设得很小），确认不会卡死、不会在失败时还打开浏览器；这一项也请如实写结论。

## 七、自查命令

```bash
git diff --stat
git diff -- "启动演示.bat"
git diff -- "启动演示.bat" | grep -E "^[+-].*(npm run|VITE_|start \"EasyStock|demo-account|fill button)" && echo "CHECK: 冻结行被改动，请还原" || echo "OK: 冻结行未改动"
grep -n "timeout.exe" "启动演示.bat" || echo "OK: 未调用 timeout.exe"
grep -n '[^ -~]' "启动演示.bat" || echo "OK: pure ASCII"
git status --short
```

## 八、提交流程（请用你自己的 GitHub 账号）

1. **任选一种**：① fork 仓库到自己账号，改完发 PR；② 请仓库负责人在 Settings → Collaborators 把你加为 collaborator，然后直接建分支推送。推荐 ①，证据最清楚。
2. 在**你自己的电脑**上操作，`git config user.name` / `git config user.email` 用**局部配置**（不加 `--global`），邮箱必须是你 GitHub 账号**已验证**的邮箱，否则 commit 页只显示灰色默认头像。
3. 若你这台机器 `github.com` 连不上（有些环境 hosts 把它指向了本机），可用 GitHub 官方的 SSH-over-443：
   ```
   ssh://git@ssh.github.com:443/<你的账号或 xiaomei123ma>/easy-stock.git
   ```
   SSH key 或 PAT 必须来自**你自己的账号**，不要借用别人的凭据。
4. 建分支（建议 `iter/launcher-polling`）→ commit → push → 发 PR 到 `master`。
5. PR 描述里写清：姓名 / 学号、只改了哪一个文件、C1–C7 逐条结论、怎么验的、哪些没验；并把「第 33 行提示与 preview 模式的已知差异」作为**范围外发现**单独提一句。
6. 由负责人 review 后合并。**不要自己直接推 `master`，不要改写已有 commit，不要 force push，不要从 `59de837` 整段 cherry-pick 旧改动**（那次包含本任务禁止的提示语修改）。

## 九、如实记录要求

- 跑不通 / 没条件跑的项写「未验证」并说明原因，不写成 PASS。
- 发现本任务范围外的问题，**只记录、不顺手改**，在 PR 里单独提一句。
- 卡住了就在 PR 或消息里说，不要猜着改、不要扩大改动范围。

## 十、交付物

| 项 | 内容 |
|---|---|
| 代码改动 | `启动演示.bat`（**仅此 1 个文件**） |
| PR | 1 个，发起人是你，描述含 C1–C7 逐条结论与范围外发现 |
| 自查结果 | 第七节命令的输出，附在 PR 描述里 |
| **不要交** | 把改好的文件发回给负责人代提交 —— 本次请走完整流程 |

---

> 有疑问直接找负责人确认，不要自行解释护栏。

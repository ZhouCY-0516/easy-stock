# 任务书 T-ITER-01 · 启动脚本通用化

> **发给**：项目队友（后续迭代的实际参与者）
> **性质**：这是一份**任务书，不是成品**。请自己动手改、自己验证、用自己的账号提交。
> **编制日期**：2026-12-09 ｜ **归属仓库**：`xiaomei123ma/easy-stock`（公开，默认分支 `master`）

---

## 一、项目背景（你没看过之前的对话，这些够了）

「存易通 EasyStock」是成都东软学院《Web 前端开发》期末作业：小微企业进销存管理系统，Vue 3 + Spring Boot + MySQL，前后端分离。系统 M1–M9 已全部实现，仓库里有完整的设计文档、用户手册和 16 页答辩 PPT。

演示时双击项目根目录的 `启动演示.bat`，会拉起两个窗口：后端 8080、前端 5173（**真后端模式，不是 mock**）。

## 二、任务目标

把一键启动脚本里**写死本机安装路径**的部分改成可移植：换一台电脑、或者 JDK / Maven 装在别的位置时，脚本仍能起得来；找不到依赖时给出清楚的提示，而不是报一堆看不懂的错误。

## 三、为什么安排这件事

- 答辩或复评若在别的机器上进行，演示环境必须能一键启动；现在脚本绑死在负责人本机的目录上，换个环境就直接失败。
- 这项改动范围小、边界清楚、可独立验收，且**不碰任何业务代码**，适合作为协作流程的第一次实操。

## 四、现状（已只读核准，按行号定位）

| 文件 | 行号 | 现状 | 是否在本任务范围 |
|---|---|---|---|
| `_start_backend.bat` | 4–6 | `set "JAVA_HOME=..."`、`set "MVN=..."`、`set "M2REPO=..."`，三行都指向本机 `D:\dev\...` | ✅ 要改 |
| `_start_backend.bat` | 11 | `"%MVN%" -o -Dmaven.repo.local="%M2REPO%" spring-boot:run` | ✅ 可调整调用方式 |
| `start-demo.sh` | 10–12 | `JAVA_HOME` / `MVN` / `M2REPO` 用 `${变量:-D:/dev/...}` 给了同样的默认值 | ✅ 要改 |
| `start-demo.sh` | 20–24 | 已有「找不到 Maven 就报错退出」的判断 | ⚠️ 保留并扩展到三项 |
| `start-demo.sh` | 54 | `npm run dev -- --host 127.0.0.1 --port 5173 --strictPort` | ❌ **命令不要改** |
| `启动演示.bat` | 全文 | 纯调度 + `ping` 延时 + 端口检查，`%~dp0` 相对定位，无写死路径 | ❌ **不要改** |
| `_start_frontend.bat` | 15 | `npm run preview -- --host 127.0.0.1 --port 5173 --strictPort`（读预构建 `dist/`） | ❌ **不要改** |

> **两侧启动模式的既有差异（2026-12-09 复核口径）**：Windows 侧 `_start_frontend.bat` 用 `npm run preview`，Git Bash / Linux / macOS 侧 `start-demo.sh` 用 `npm run dev`。两者**都是当前既定的正确状态**，本任务一律保持原样、不统一、不互相拉齐；「不统一」的理由见第五节约束 4。

## 五、硬性约束（护栏，违反要打回）

1. **只允许改** `_start_backend.bat` 和 `start-demo.sh` 两个文件；`_start_frontend.bat`、`启动演示.bat` 尤其不要动。
2. **禁止修改**：`easy-stock-web/src/**`、`easy-stock-server/src/**`、`easy-stock-web/mock/**`、`vite.config.ts`、`docs/**`（含 README）、`*.sql`、答辩 PPT。
3. 不得新增 / 删除页面、接口、数据库表，不得改动任何已冻结的决策口径。
4. **所有启动命令一律保持原样，一个字都不要改**：`_start_frontend.bat` 继续 `npm run preview`（读预构建 `dist/`），`start-demo.sh` 继续 `npm run dev`；两侧同为端口 5173、`VITE_USE_MOCK=false`。两侧模式不一致是**既有事实**，本任务**不统一、不互相拉齐** —— 把 sh 侧改成 preview 会让它额外依赖预先 `npm run build` 产出 `dist/`，该链路在 Git Bash / Linux / macOS 从未实测，属于扩大范围。后端 CORS 白名单只放行 `localhost:5173` / `127.0.0.1:5173` / 4173，换端口会 403。（本条口径 2026-12-09 复核定稿。）
5. **`.bat` 保持纯 ASCII**：历史上中文提示在 cmd 下乱码过，脚本内提示语一律英文；不要用 `timeout.exe`（在本机不可靠），延时沿用 `ping`。
6. 改了 `src/` 或 `vite.config.ts` 才需要 `npm run build`；本任务**不需要**重新构建，`dist/` 不受影响。

## 六、验收标准（每条都要能判定）

| # | 判定条件 |
|---|---|
| A1 | 两个脚本里不再出现指向某台机器私有目录的绝对路径作为「唯一可用值」；允许作为可覆盖的兜底默认或注释示例 |
| A2 | 三项依赖都支持由环境变量 / 参数在外部指定；未指定时有合理的探测顺序 |
| A3 | 任一依赖找不到时，打印可读提示（说明缺什么、怎么设置）并退出，不抛一屏堆栈 |
| A4 | 在负责人本机（原目录仍存在）双击 `启动演示.bat`，后端 8080 与前端 5173 都能监听 |
| A5 | 模拟「依赖不在原路径」的场景（例如改用另一处 JDK / Maven，或临时重命名原目录）仍能启动，或明确报出可读提示 |
| A6 | `start-demo.sh` 在 Git Bash 下 `bash -n` 语法检查通过；`.bat` 在 cmd 下无乱码 |
| A7 | `git diff --stat` 只涉及上述两个文件 |
| A8 | 两个脚本里的 `npm run` 命令行、端口参数与 `VITE_USE_MOCK` 与改动前**逐字一致**；`git diff` 中不出现这些行的增删 |

> A4 / A5 若因没有第二台环境而**无法实测**，就在 PR 里如实写「未验证 + 原因」，不要写通过。这条比结果更重要。

## 七、自查命令

```bash
git diff --stat
git diff -- _start_backend.bat start-demo.sh
grep -n "D:" _start_backend.bat start-demo.sh
git diff -- _start_backend.bat start-demo.sh | grep -E "^[+-].*(npm run|VITE_USE_MOCK|--port)" && echo "CHECK: 启动命令被改动，请还原" || echo "OK: 启动命令未改动"
bash -n start-demo.sh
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
4. 建分支（建议 `iter/start-scripts-portable`）→ commit → push → 发 PR 到 `master`。
5. PR 描述里写清：姓名 / 学号、改了哪两个文件、八条验收标准逐条结论、怎么验的、哪些没验。
6. 由负责人 review 后合并。**不要自己直接推 `master`，不要改写已有 commit，不要 force push。**

## 九、如实记录要求

- 跑不通 / 没条件跑的项写「未验证」并说明原因，不写成 PASS。
- 发现本任务范围外的问题（比如某个页面报错），**只记录、不顺手改**，在 PR 里单独提一句。
- 卡住了就在 PR 或消息里说，不要猜着改、不要扩大改动范围。

## 十、交付物

| 项 | 内容 |
|---|---|
| 代码改动 | `_start_backend.bat`、`start-demo.sh`（2 个文件） |
| PR | 1 个，发起人是你，描述含逐条验收结论 |
| 自查结果 | 第七节命令的输出，附在 PR 描述里 |
| **不要交** | 把改好的文件发回给负责人代提交 —— 本次请走完整流程 |

---

> 有疑问直接找负责人确认，不要自行解释护栏。

# 咨询主链路验证体系

> 对应范围：登录后的咨询、按需 RAG、引用、会话材料。  
> 机器门禁仍以 `./scripts/verify.sh` 为准。本目录补的是 **验证仪、测试集、回归集、样例和材料**。

业界对 RAG / LLM 应用的落地验证通常拆成四层，而不是只靠手工点几句：

| 层 | 名称 | 何时跑 | 判定 |
|---|---|---|---|
| L0 | 工程门禁 | 每次改代码 | `verify.sh`：单测、类型检查、构建 |
| L1 | 回归集 | 每次改路由 / 检索 / Prompt | 确定性断言，必须全绿 |
| L2 | 测试集 / 黄金集 | 改模型、切块、Prompt 后，以及发版前 | 检索命中、引用、拒答、材料事实；允许对生成文本做关键词约束，不断言整篇原文 |
| L3 | 现场验证仪 | 本机或预发服务已启动 | 真实 HTTP + 页面；记录延迟与引用 |

原则：

1. **先测检索，再测生成。** 引用没命中时，不要先改 Prompt。
2. **回归集必须可重复。** 不依赖真实大模型措辞。
3. **黄金集不断言整段回答。** 只约束：是否检索、引用是否出现、材料中的关键事实、禁止编造的内容。
4. **负例不少于约 20%。** 闲聊、库中没有的主题、材料未写明的事实，正确行为是不引用或明确说不确定。
5. **线上失败要回灌。** 每修一个真实缺陷，就在回归集加一条。

---

## 1. 验证仪

验证仪是执行入口，不是又一套业务代码。

| 仪器 | 入口 | 覆盖 |
|---|---|---|
| 工程验证仪 | `./scripts/verify.sh` | L0 |
| 回归验证仪 | `verify.sh --backend` 读取 `src/test/resources/eval/regression-*.jsonl` | L1 |
| 现场验证仪 | `python scripts/eval_live.py` | L2/L3，需要后端已启动 |

现场验证仪默认打 `http://127.0.0.1:8080`，账号 `admin` / `123456`。服务未起或模型不可达时退出码非 0，并打印 `BLOCKED` 原因。

现场验证仪检查：

- 闲聊无 `citations`
- 法律问句回答完成后有 `citations`
- 上传材料后，回答包含材料中的关键事实
- 记录整轮耗时，不把耗时当作 CI 红线

---

## 2. 回归集

路径：`src/test/resources/eval/`

| 文件 | 用途 |
|---|---|
| `regression-intent.jsonl` | 意图门：SKIP / RETRIEVE / UNSURE |
| `regression-retrieve.jsonl` | 合成切片上的重排：问句应优先命中含区分词的切片 |
| `regression-flow.jsonl` | 咨询契约：闲聊无引用、法律问句有引用、材料事实进入回答 |

回归集特点：短、稳、可在 H2 + Mock LLM 下跑完。失败即阻断。

---

## 3. 测试集 / 黄金集

路径：`src/test/resources/eval/golden-chat.jsonl`

按风险分层，而不是堆砌同义问句：

| 类别 | 目标占比 | 本库首批 |
|---|---|---|
| 单主题法律检索 | ~35% | 劳动合同解除、二倍工资、租赁返还 |
| 会话材料事实 | ~15% | 押金金额、合同编号 |
| 闲聊 / 拒检 | ~20% | 你好、谢谢、你是谁 |
| 库内无直接条文 | ~15% | 押金：当前知识库无「押金」切片，应承认不足并落到租赁相邻条款 |
| 追问 / 模糊 | ~15% | 「那我能要多少」「继续」 |

每条黄金样例至少包含：`id`、`query`、`expect.needRag`、`expect.citations`、可选 `mustInclude` / `mustNotInclude`、可选 `material`。

---

## 4. 测试材料

路径：`src/test/resources/eval/materials/` 与 `knowledge/`

| 文件 | 用途 |
|---|---|
| `materials/lease-deposit-8600.txt` | 会话上传：押金 8600、编号 HT-2026-8600 |
| `materials/labor-termination-note.txt` | 会话上传：解除通知日期与理由 |
| `knowledge/labor-contract-sample.txt` | 合成知识：劳动合同解除与二倍工资 |
| `knowledge/lease-neighbor-sample.txt` | 合成知识：租赁期限届满返还租赁物，不含押金 |
| `knowledge/lease-deposit-sample.txt` | 合成知识：明确写押金返还，供 Hit@3 / 重排 |

当前生产库 437 条切片中含「押金」为 0，见 ledger DW-013。黄金集里的押金问句按这个事实出题，不假装库里已有押金专条。

---

## 5. 用例字段约定

```json
{
  "id": "intent-001",
  "query": "你好",
  "tags": ["chitchat", "regression"],
  "expect": { "intent": "SKIP" }
}
```

- `mustInclude`：回答或材料上下文中必须出现的事实
- `mustNotInclude`：禁止出现的编造或越权内容
- `citations`：`empty` / `required`
- `material`：相对 `materials/` 的文件名；有则先上传再提问

---

## 6. 本阶段不做

- 不把 LLM-as-judge 接入 `verify.sh`
- 不把现场验证仪绑进每次提交门禁
- 不在本轮做 100～300 条全量黄金集；先把分层、字段和首批样例落地，再按真实失败回灌

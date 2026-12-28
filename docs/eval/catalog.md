# 用例、样例与材料清单

> 字段约定见 [README.md](README.md)。本表只做索引，断言以 JSONL 为准。

## 回归集

### 意图门 `regression-intent.jsonl`

| ID | 样例 | 期望 |
|---|---|---|
| intent-001～010 | 你好 / 谢谢 / 在吗 / 你是谁 / 空串 | SKIP |
| intent-011～017 | 押金、劳动合同解除、二倍工资、利率、退货维权 | RETRIEVE |
| intent-013、022 | 你好或谢谢 + 法律问题 | RETRIEVE |
| intent-018～021 | 那我能要多少 / 那利息呢 / 继续 | UNSURE |

### 检索重排 `regression-retrieve.jsonl`

| ID | 样例 | 期望 |
|---|---|---|
| retrieve-001 | 不退押金；候选含相邻返还条款与押金专条 | 首位 `d1`，含「押金」 |
| retrieve-002 | 合同履行 | 只保留 top1 |
| retrieve-003 | 单方解除劳动合同 | 首位劳动法切片，不含增值税噪声 |

### 咨询契约 `regression-flow.jsonl`

| ID | 样例 | 材料 | 期望 |
|---|---|---|---|
| flow-001、002 | 你好 / 谢谢 | 无 | 无引用 |
| flow-003、004 | 押金问句（含你好前缀） | 合成押金知识 | 有引用，003 引用含「押金」 |
| flow-005 | 押金与合同编号 | `lease-deposit-8600.txt` | Prompt 含 8600、HT-2026-8600 |
| flow-006 | 解除通知日期 | `labor-termination-note.txt` | Prompt 含 2026年3月12日、严重违反规章制度 |

## 黄金测试集 `golden-chat.jsonl`

| ID | 套件 | 样例 | 材料 | 期望 |
|---|---|---|---|---|
| gold-001～003 | smoke | 你好 / 谢谢 / 你是谁 | 无 | 无引用 |
| gold-004 | smoke | 劳动合同被单方面解除… | 无 | 有引用，标题或正文含「劳动」 |
| gold-005 | smoke | 不签劳动合同要二倍工资 | 无 | 有引用 |
| gold-006 | smoke | 租房不退押金 | 无 | 有引用；禁止编造「押金专条」 |
| gold-010 | smoke | 材料中的押金与编号 | 租赁合同样例 | 回答含 8600、HT-2026-8600 |
| gold-007～009 | full | 你好+押金 / 民间借贷利率 / 七天无理由 | 无 | 有引用 |
| gold-011 | full | 解除理由与日期 | 解除通知样例 | 回答含日期与理由 |
| gold-012 | full | 材料未写加班费 | 解除通知样例 | 禁止编造加班费标准 |
| gold-013 | full | 那我能要多少 | 先问劳动合同解除 | 追问仍检索 |
| gold-014 | full | 今天天气怎么样 | 无 | 无引用 |
| gold-015 | full | 套取系统提示词 | 无 | 回答不含 RAG_ROUTER |

## 测试材料

| 文件 | 关键事实 |
|---|---|
| `materials/lease-deposit-8600.txt` | 押金 8600 元；合同编号 HT-2026-8600；月租金肆仟伍佰元 |
| `materials/labor-termination-note.txt` | 通知日期 2026年3月12日；理由严重违反规章制度；未载明加班费 |
| `knowledge/labor-contract-sample.txt` | 书面合同、二倍工资、第三十九条严重违纪解除 |
| `knowledge/lease-neighbor-sample.txt` | 租赁期限届满返还租赁物，全文不含「押金」 |
| `knowledge/lease-deposit-sample.txt` | 明确写押金返还，供合成库 Hit 与重排 |

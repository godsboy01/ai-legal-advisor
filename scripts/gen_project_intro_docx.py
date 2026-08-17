# -*- coding: utf-8 -*-
"""生成《项目介绍书》Word 文档（管理层精简版，与 项目介绍书.md 同期维护）。"""

from datetime import date

from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn
from docx.shared import Cm, Pt

OUT = r"D:\Users\Winston\Documents\code\ai-legal-advisor\项目介绍书.docx"


def set_run_font(run, name="微软雅黑", size=11, bold=False):
    run.bold = bold
    run.font.size = Pt(size)
    run.font.name = name
    run._element.rPr.rFonts.set(qn("w:eastAsia"), name)


def add_heading_cn(doc, text, level=1):
    p = doc.add_heading(text, level=level)
    for run in p.runs:
        set_run_font(run, size=16 if level == 1 else 13, bold=True)
    return p


def add_para(doc, text, size=11, bold=False, center=False, space_after=8):
    p = doc.add_paragraph()
    if center:
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_after = Pt(space_after)
    p.paragraph_format.line_spacing = 1.35
    run = p.add_run(text)
    set_run_font(run, size=size, bold=bold)
    return p


def add_bullet(doc, text, size=11):
    p = doc.add_paragraph(style="List Bullet")
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.line_spacing = 1.3
    if p.runs:
        p.runs[0].text = text
        set_run_font(p.runs[0], size=size)
    else:
        run = p.add_run(text)
        set_run_font(run, size=size)
    return p


def set_cell_text(cell, text, bold=False, size=10):
    cell.text = ""
    p = cell.paragraphs[0]
    run = p.add_run(text)
    set_run_font(run, size=size, bold=bold)


def add_table(doc, headers, rows):
    table = doc.add_table(rows=1 + len(rows), cols=len(headers))
    table.style = "Table Grid"
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    for i, h in enumerate(headers):
        set_cell_text(table.rows[0].cells[i], h, bold=True, size=10)
    for r_idx, row in enumerate(rows):
        for c_idx, val in enumerate(row):
            set_cell_text(table.rows[r_idx + 1].cells[c_idx], val, size=10)
    doc.add_paragraph()
    return table


def main():
    doc = Document()
    for section in doc.sections:
        section.top_margin = Cm(2.5)
        section.bottom_margin = Cm(2.5)
        section.left_margin = Cm(2.8)
        section.right_margin = Cm(2.8)

    add_para(doc, "AiLegalAdvisor", size=22, bold=True, center=True, space_after=6)
    add_para(doc, "项目介绍书", size=18, bold=True, center=True, space_after=16)
    add_para(doc, "AI 法律顾问系统（阶段汇报）", size=12, center=True, space_after=4)
    add_para(doc, f"编制日期：{date.today().isoformat()}", size=10, center=True, space_after=4)
    add_para(doc, "文档用途：领导审阅 / 阶段汇报", size=10, center=True, space_after=20)

    add_heading_cn(doc, "一、项目概述", 1)
    add_para(
        doc,
        "AiLegalAdvisor（AI 法律顾问）是一套面向法律咨询辅助场景的应用系统。"
        "系统支持用户注册登录、多轮流式对话、材料上传、法规知识库检索增强（RAG），"
        "并通过统一接口接入多家大模型服务，为后续切换至本地部署模型预留扩展能力。",
    )
    add_para(
        doc,
        "当前定位为可演示、可迭代的产品雏形：主咨询闭环、法条级引用与多厂商切换已可用；"
        "回答内容仅供一般性参考，不构成正式法律意见或代理服务。",
    )

    add_heading_cn(doc, "二、使用的基础技术", 1)
    add_para(
        doc,
        "本项目采用前后端分离的单体架构，技术选型以稳定、易维护、便于后续私有化部署为原则。",
    )

    add_heading_cn(doc, "（一）应用层技术", 2)
    add_table(
        doc,
        ["层次", "技术选型", "说明"],
        [
            ["后端", "Java 17 + Spring Boot", "业务 API、鉴权、会话与流式输出"],
            ["前端", "Vue 3 + TypeScript + Element Plus", "咨询界面、知识库与管理页"],
            ["数据", "MySQL + MyBatis-Plus", "用户、会话、文献、模型配置等持久化"],
            ["安全", "Spring Security + JWT", "登录鉴权与接口保护"],
            ["文档解析", "PDFBox / Apache POI", "法规文献 PDF、Word 抽文本"],
        ],
    )

    add_heading_cn(doc, "（二）大模型与知识增强", 2)
    add_table(
        doc,
        ["能力", "技术方式", "说明"],
        [
            ["多厂商接入", "LangChain4j + OpenAI 兼容协议", "统一封装 DeepSeek / 通义等云端 API"],
            ["统一调用接口", "LLM Gateway / 工作台配置", "业务侧不绑定单一厂商，可切换模型"],
            ["流式对话", "SSE（Server-Sent Events）", "打字机式实时输出，可停止生成"],
            ["知识增强", "RAG + 法条级切片", "优先按「第×条」切片；默认关键词检索，可选混合检索"],
            ["本地模型预留", "同一套 OpenAI 兼容接口", "后续可对接本地部署推理服务"],
        ],
    )
    add_para(
        doc,
        "要点：系统已完成「多厂商云端 API 汇聚」，对业务暴露通用调用接口；"
        "只要本地大模型提供 OpenAI 兼容接口，即可纳入同一调用链路，无需重写咨询业务。",
    )

    add_heading_cn(doc, "三、当前已具备能力", 1)
    add_bullet(doc, "账号体系：注册 / 登录，支持管理员角色")
    add_bullet(doc, "法律咨询：多会话、流式回答、可停止生成；侧栏可折叠、长回答独立滚动")
    add_bullet(doc, "材料管理：合同/截图等文件挂接会话（本地存储）")
    add_bullet(doc, "法规知识库：分类上传；优先法条切片并保留条号/章节；ADMIN 可重切")
    add_bullet(doc, "对话引用：参考依据展示 + 原文抽屉核对")
    add_bullet(doc, "LLM 工作台：管理员配置多家厂商密钥与默认模型，聊天页切换调用")
    add_bullet(doc, "基础运维能力：限流、操作日志、链路追踪标识、生产密钥环境变量分层")

    add_heading_cn(doc, "四、后续建设方向", 1)
    add_para(
        doc,
        "总体路线：先通过云端算力完成能力验证与联调模拟，再逐步过渡到物理设备上的私有化部署，"
        "最终形成「业务系统自有 + 模型可本地推理」的可控架构。",
    )

    add_heading_cn(doc, "（一）总体路径", 2)
    add_table(
        doc,
        ["阶段", "部署形态", "目标"],
        [
            [
                "第一步（当前→近期）",
                "云算力平台搭建与模拟",
                "用云端大模型与云资源快速验证产品能力、接口规范与运维流程",
            ],
            [
                "第二步（过渡）",
                "统一接口对接本地模型服务",
                "在云端业务系统不变前提下，将推理切换到内网/本地兼容接口",
            ],
            [
                "第三步（落地）",
                "物理设备私有化部署",
                "业务与模型均部署在自有机房/专用设备，满足数据不出域与自主可控",
            ],
        ],
    )

    add_heading_cn(doc, "（二）第一步：云算力平台搭建（模拟验证）", 2)
    add_bullet(doc, "在云端完成业务系统部署联调（前后端、数据库、对象存储等按需上云）")
    add_bullet(doc, "继续以多厂商云 API 提供推理算力，验证咨询质量、并发与成本模型")
    add_bullet(doc, "固化「通用 LLM 接口」规范，作为后续替换本地模型的标准入口")
    add_bullet(doc, "完善知识库语料管理、权限与审计，形成可演示、可内测的运行基线")

    add_heading_cn(doc, "（三）第二步：通用接口接本地部署大模型", 2)
    add_bullet(doc, "保持现有多厂商网关与工作台机制，新增/切换指向本地推理服务的端点")
    add_bullet(doc, "要求本地模型服务兼容 OpenAI 风格接口（聊天补全 / 可选 Embedding）")
    add_bullet(doc, "优先验证：延迟、稳定性、上下文长度、法规 RAG 召回效果")
    add_bullet(doc, "业务代码尽量少改：换模型主要改配置，不改咨询主流程")

    add_heading_cn(doc, "（四）第三步：物理设备私有化部署", 2)
    add_bullet(doc, "采购或复用 GPU/推理服务器等物理设备，在内网部署模型推理服务")
    add_bullet(doc, "业务系统、数据库、知识库与模型同域部署，敏感数据不出外网")
    add_bullet(doc, "配套监控、备份、限流与密钥管理，达到可持续运维标准")
    add_bullet(doc, "视需要逐步关闭对外云 API 依赖，实现推理链路私有化")

    add_heading_cn(doc, "五、近期工作建议", 1)
    add_table(
        doc,
        ["优先级", "事项", "说明"],
        [
            ["高", "会话材料进模型分析", "上传合同后自动抽取文本参与回答，提升实用价值"],
            ["高", "知识库权限隔离", "管理员与普通用户职责分离，降低误删/越权风险"],
            ["中", "混合检索验收", "配置兼容 Embedding 后开启 hybrid，降低关键词误命中"],
            ["中", "云端环境与接口规范", "固化演示/内测环境，沉淀厂商配置与流式约定"],
            ["低", "对象存储 / 私有化预研", "支撑多机部署，并验证本地推理对接路径"],
        ],
    )

    add_heading_cn(doc, "六、结语", 1)
    add_para(
        doc,
        "本项目已具备 AI 法律顾问的可演示能力：主咨询链路完整，法规引用具备法条级可核对能力，"
        "大模型侧已实现多厂商 API 汇聚与统一调用。后续将按"
        "「云算力模拟验证 → 通用接口接本地模型 → 物理设备私有化部署」"
        "分步推进，近期优先补齐材料分析与权限硬化，既控制投入，又保障最终数据与算力自主可控。",
    )
    add_para(doc, "以上供领导审阅。详细技术说明见同目录《项目介绍书.md》。如需补充投资估算、设备清单或演示计划，可另附专项材料。")
    add_para(doc, "")
    add_para(doc, "— 文档结束 —", size=10, center=True)

    doc.save(OUT)
    print("OK", OUT)


if __name__ == "__main__":
    main()

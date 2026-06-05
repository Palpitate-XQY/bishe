# 智慧社区 (Smart Community) Design System

## 1. 设计概述 (Design Overview)
本系统前端采用 **"Cinematic Liquid Glass" (电影级液态玻璃)** 与 **"Cinematic Hero"** 深色主题风格。整体设计强调沉浸式体验、高级排版、流动光影以及玻璃拟物化 (Glassmorphism) 层级结构。

## 2. 颜色规范 (Color Palette)
基于深色模式，色彩主要由深海蓝灰和半透明白构成，通过光影层级区分：
- **背景色主干**: 深海蓝灰系 (如 `rgba(8, 21, 37, ...)` 和 `rgba(7, 19, 34, ...)`)
- **前景色 (文字)**: 纯白 `hsl(0, 0%, 100%)` / 白色带透明度 (常规可用 `rgba(255, 255, 255, 0.88)`，极弱文字 placeholder `0.45`)
- **主色 (Primary)**: 蓝绿色渐变 `linear-gradient(135deg, rgba(61, 169, 227, 0.86), rgba(74, 198, 168, 0.8))`，配以半透明的边缘高光。
- **成功色 (Success)**: 翠绿系渐变 `linear-gradient(135deg, rgba(52, 180, 132, 0.82), rgba(93, 205, 166, 0.74))`。
- **边框与高光**: 舍弃实色边框，高度依赖半透明白色 (例如 `rgba(255, 255, 255, 0.1)` 至 `0.18` 之间) 作为边框和内发光分割线。

## 3. 排版体系 (Typography)
项目集成了 Google Fonts 的两款现代大厂常用字体组合：
- **Heading (标题字体)**: `Instrument Serif`, serif
  - 定义：复古、优雅，具有电影感与传统人文气息，适合大号标题与统计数据展示。
  - Tailwind 类名: `font-heading`
- **Body (正文字体)**: `Barlow`, sans-serif
  - 定义：干净、利落的现代无衬线字体，字高规整，非常适合仪表盘与长文阅读。
  - Tailwind 类名: `font-body`

## 4. 核心视觉组件 (Visual Components)

### 4.1 Liquid Glass (常规液态玻璃)
用于界面的普通卡片、面板：
- **混合模式**: `luminosity`
- **背景模糊**: `blur(8px)`
- **背景色**: 极低的白底 `rgba(255, 255, 255, 0.01)`
- **光效描边**: 利用伪元素遮罩 (`-webkit-mask`) 实现带有垂直光感的渐变边框描边（上下强边缘、中间透明）。
- CSS 类: `.liquid-glass`

### 4.2 Liquid Glass Strong (增强版液态玻璃)
用于非常凸起或浮置的图层（如模态框、重要焦点卡片）：
- **背景模糊**: 重度毛玻璃模糊 `blur(50px)`，创造物理隔离感。
- **阴影**: 叠加外部投影 `4px 4px 4px rgba(0, 0, 0, 0.05)` 与明显的内发光 `inset 0 1px 1px rgba(255, 255, 255, 0.15)`。
- CSS 类: `.liquid-glass-strong`

## 5. 动效与微交互 (Animations)
引入平滑细腻的入场动画与交互反馈，保证交互的高级感：
- **Fade In Up (向上淡入)**: 元素从下方 `24px` 处平滑上浮并显现，时长 `0.6s` (`.animate-fade-in-up`)。
- **Blur In (模糊渐显)**: 从极度模糊状态 `blur(10px)` 向清晰过渡，并伴随上升效果，展现高级影视感开场 (`.animate-blur-in`)。
- 整个应用支持平滑滚动（`scroll-behavior: smooth`），滚动条经过半透明美化。

## 6. 组件库主题重构 (Element Plus Overrides)
针对基础 UI 库（Element Plus）进行了深度的暗色拟物化重制：
- **表单控件 (Input, Select, DatePicker)**: 采用较大的圆角 `12px`，底色换用半透明 `rgba(255,255,255,0.06)`，搭配弱白光边框。
- **表格 (Table)**: 摒弃传统线框表，采用整体圆角化包围结构，结合液态暗背景 `rgba(6, 19, 34, 0.5)`，Hover 状态以白色透明度提亮。
- **按钮 (Buttons)**: 全圆角风格 `9999px`，主按钮使用玻璃质感下的光效彩色渐变；次要和朴素按钮使用发光玻璃底色。
- **弹框层 (Dialog, Drawer)**: `blur(14px)` 大面积毛玻璃透出下层结构，圆角提高至 `22px`。
- **分页器 (Pagination)**: 激活态呈现出泛着蓝光的玻璃胶囊形设计。

package demo16.backend.util;

import java.util.Locale;

/** Canonical task modes shared by plan-driven learning modules. */
public final class LearningTaskMode {
    private LearningTaskMode() {}

    public static String resolve(String module, String taskName) {
        String name = taskName == null ? "" : taskName.toLowerCase(Locale.ROOT);
        String type = module == null ? "" : module.toUpperCase(Locale.ROOT);
        if ("VOCABULARY".equals(type)) {
            if (name.contains("拼写") || name.contains("听写")) return "SPELLING";
            if (name.contains("搭配") || name.contains("短语")) return "COLLOCATION";
            if (name.contains("语境") || name.contains("例句")) return "CONTEXT";
            return "RECOGNITION";
        }
        if ("LISTENING".equals(type)) {
            if (name.contains("精听") || name.contains("听写")) return "DICTATION";
            if (name.contains("同义") || name.contains("替换")) return "PARAPHRASE";
            if (name.contains("主旨")) return "MAIN_IDEA";
            if (name.contains("细节")) return "DETAIL";
            return "COMPREHENSION";
        }
        if ("SPEAKING".equals(type)) {
            if (name.contains("看图") || name.contains("图片")) return "PICTURE_DESCRIPTION";
            if (name.contains("情景") || name.contains("角色")) return "ROLE_PLAY";
            if (name.contains("复述") || name.contains("跟读")) return "RETELLING";
            return "TOPIC_RESPONSE";
        }
        if ("READING".equals(type)) {
            if (name.contains("长难句")) return "SENTENCE_ANALYSIS";
            if (name.contains("新闻")) return "NEWS";
            if (name.contains("技巧") || name.contains("方法")) return "STRATEGY";
            return "COMPREHENSION";
        }
        if ("GRAMMAR".equals(type)) {
            if (name.contains("虚拟")) return "SUBJUNCTIVE";
            if (name.contains("时态")) return "TENSE";
            if (name.contains("从句")) return "CLAUSE";
            if (name.contains("填空")) return "CLOZE";
            return "MIXED";
        }
        return "GENERAL";
    }

    public static String instructions(String module, String mode) {
        return switch (module == null ? "" : module.toUpperCase(Locale.ROOT)) {
            case "VOCABULARY" -> switch (mode) {
                case "SPELLING" -> "重点训练单词拼写和词形变化，不要只做词义选择。";
                case "COLLOCATION" -> "重点训练固定搭配和短语，在句子中辨析搭配。";
                case "CONTEXT" -> "重点训练语境词义，使用短句让学生根据上下文判断。";
                default -> "重点训练词义识别、发音和记忆，提供明确例句。";
            };
            case "LISTENING" -> switch (mode) {
                case "DICTATION" -> "生成短听力材料和听写任务，关注关键词、连读和数字信息。";
                case "PARAPHRASE" -> "重点训练听力中的同义替换和改写辨析。";
                case "MAIN_IDEA" -> "题目集中考查主旨、目的和说话人态度。";
                case "DETAIL" -> "题目集中考查时间、地点、数字和具体事实。";
                default -> "覆盖主旨、细节、推断和态度四类听力理解题。";
            };
            case "SPEAKING" -> switch (mode) {
                case "PICTURE_DESCRIPTION" -> "生成看图描述任务，要求按位置、人物、动作和细节组织表达。";
                case "ROLE_PLAY" -> "生成双角色情景对话任务，给出角色目标和必须表达的信息。";
                case "RETELLING" -> "生成短材料复述任务，要求复述要点而不是自由发挥。";
                default -> "生成1-2分钟主题回答，给出3-4个必须覆盖的要点。";
            };
            case "READING" -> switch (mode) {
                case "SENTENCE_ANALYSIS" -> "生成长难句分析材料，题目聚焦主干、从句、指代和逻辑关系。";
                case "NEWS" -> "生成新闻体短文，题目聚焦事实、时间线和信息来源。";
                case "STRATEGY" -> "生成阅读技巧训练，题目要求说明定位、排除和推断过程。";
                default -> "生成阅读材料并覆盖主旨、细节、推断和词义题。";
            };
            case "GRAMMAR" -> switch (mode) {
                case "SUBJUNCTIVE" -> "所有题目围绕虚拟语气，覆盖 if、wish、suggest 等结构。";
                case "TENSE" -> "所有题目围绕时态综合辨析，覆盖时间标志和语境。";
                case "CLAUSE" -> "所有题目围绕定语、名词、状语从句及连接词。";
                case "CLOZE" -> "生成语法填空风格题目，要求根据上下文填写词形或结构。";
                default -> "生成综合语法选择题，知识点分布均衡。";
            };
            default -> "严格根据任务模式生成训练内容。";
        };
    }
}

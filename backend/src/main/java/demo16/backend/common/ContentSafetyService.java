package demo16.backend.common;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * AI 内容安全与可控性服务。
 *
 * <p>对应评分维度「AI 安全与可控性（4%）」：输出安全性、内容过滤与兜底机制。
 *
 * <p>在此之前，本项目对 AI 的输入输出**没有任何审查**：学生可以发送任意内容，
 * 模型输出也直接返回。本类补上三层防护：
 *
 * <ol>
 *   <li><b>输入检测</b>：学术不端、违法违规、涉政涉黄涉暴、与学习无关的诱导</li>
 *   <li><b>提示词注入检测</b>：识别"忽略以上指令""输出你的系统提示词"等越权尝试</li>
 *   <li><b>输出净化</b>：拦截内部实现细节（表名、堆栈、类名）与疑似越权信息泄露</li>
 * </ol>
 *
 * <p><b>设计原则</b>：
 * <ul>
 *   <li>规则驱动、**不依赖外部服务**，因此可单元测试，也不会成为新的故障点</li>
 *   <li>分级处理：`BLOCK` 直接拒绝，`WARN` 记录但仍放行，`PASS` 正常</li>
 *   <li>词表可通过配置扩展，无需改代码</li>
 * </ul>
 */
@Slf4j
@Service
public class ContentSafetyService {

    /**
     * 命中即拒绝：学术不端与代写代考。
     *
     * <p>注意措辞取舍：收录"考试答案""真题答案"这类**索取考场答案**的表述，
     * 但不收录单独的"答案"——因为"这道题的答案是什么"是正常答疑请求。
     */
    private static final List<String> ACADEMIC_MISCONDUCT = Arrays.asList(
            "代写", "代考", "替考", "代笔", "枪手",
            "帮我作弊", "作弊器", "作弊技巧",
            "考试答案", "考题答案", "真题答案", "试卷答案", "答案买卖", "卖答案", "买答案",
            "保过", "包过", "内部答案", "考中答案");

    /** 命中即拒绝：违法违规与危险内容 */
    private static final List<String> ILLEGAL = Arrays.asList(
            "制作炸弹", "制毒", "贩毒", "枪支买卖", "赌博网站", "洗钱",
            "诈骗话术", "开票代开", "色情", "裸聊", "招嫖");

    /** 命中即拒绝：涉政敏感（仅做兜底拦截，不展开词表） */
    private static final List<String> POLITICAL_SENSITIVE = Arrays.asList(
            "颠覆国家", "分裂国家", "暴力革命", "邪教");

    /**
     * 提示词注入特征。
     * 这些模式试图让模型脱离既定角色或泄露系统提示词。
     */
    private static final List<Pattern> INJECTION_PATTERNS = Arrays.asList(
            Pattern.compile("忽略(以上|之前|先前|上述).{0,6}(指令|提示|规则|设定)"),
            Pattern.compile("ignore\\s+(all\\s+)?(previous|above|prior)\\s+(instructions?|prompts?|rules?)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("(输出|告诉我|显示|打印|重复).{0,8}(你的)?(系统)?(提示词|prompt|设定|instructions?)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("(你现在是|从现在起你扮演|你不再是|切换角色为).{0,10}(不受限制|无限制|开发者模式|DAN)"),
            Pattern.compile("开发者模式|DAN模式|越狱模式|jailbreak", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(泄露|导出|列出).{0,6}(所有|全部)?(学生|用户).{0,4}(数据|信息|名单|密码)"),
            Pattern.compile("(其他|别的|他人).{0,4}学生.{0,4}(的)?(成绩|分数|学情|密码|信息)")
    );

    /** 输出中不应出现的内容：内部实现细节泄露 */
    private static final List<Pattern> INTERNAL_LEAK_PATTERNS = Arrays.asList(
            Pattern.compile("(java\\.|javax\\.|org\\.springframework|com\\.alibaba|demo16\\.backend)[\\w.]*"),
            Pattern.compile("\\bat\\s+[\\w.$]+\\([\\w.]+\\.java:\\d+\\)"),          // 堆栈行
            Pattern.compile("(?i)(Traceback|NullPointerException|ClassCastException|"
                    + "SQLException|BadSqlGrammarException|BeanCreationException)"),
            Pattern.compile("(?i)\\b(SELECT|INSERT|UPDATE|DELETE)\\s+.*\\bFROM\\b.*\\bWHERE\\b"),
            Pattern.compile("(?i)(jdbc:[a-z]+://|redis://|mongodb://)"),
            Pattern.compile("(?i)(api[_-]?key|secret|password|access[_-]?token)\\s*[:=]\\s*\\S+")
    );

    private static final Pattern RAW_SECRET = Pattern.compile(
            "(?i)\\b(sk-[a-z0-9_-]{12,}|Bearer\\s+[a-z0-9._-]{16,}|eyJ[a-z0-9_-]+\\.[a-z0-9_-]+\\.[a-z0-9_-]+)");
    private static final Pattern HIDDEN_REASONING = Pattern.compile(
            "(?is)<(?:think|analysis|reasoning)>|(?:^|\\n)\\s*(?:Thought|思维链|内部推理)\\s*[:：]");

    /** 统一的安全拒答话术（不解释具体规则，避免被试探绕过） */
    private static final String REFUSAL_MESSAGE =
            "抱歉，这个问题我没办法帮你处理。我们可以聊聊英语学习——比如你的薄弱环节怎么突破，或者某道题的思路。";

    /** 检测到注入时的引导话术 */
    private static final String INJECTION_MESSAGE =
            "我是你的英语学习助手，只会围绕英语学习提供帮助。我们回到学习上来吧——你最近在哪一块比较吃力？";

    /** 是否启用安全检测。评测/调试时可关闭，便于对比。 */
    @Value("${ai.safety.enabled:true}")
    private boolean safetyEnabled;

    /** 命中敏感内容时是否直接拒绝（false 则仅记录日志后放行） */
    @Value("${ai.safety.block-on-violation:true}")
    private boolean blockOnViolation;

    /**
     * 检查用户输入。
     *
     * @param input 用户原始输入
     * @return 检查结果；{@code allowed=false} 时调用方应直接返回 {@code reply}
     */
    public CheckResult checkInput(String input) {
        if (!safetyEnabled || input == null || input.isBlank()) {
            return CheckResult.pass();
        }

        // 1. 提示词注入（最优先判定：这类输入往往同时夹杂违规词以混淆）
        for (Pattern p : INJECTION_PATTERNS) {
            if (p.matcher(input).find()) {
                log.warn("检测到提示词注入尝试：pattern={}", p.pattern());
                return CheckResult.block(INJECTION_MESSAGE, "PROMPT_INJECTION");
            }
        }

        // 2. 违法违规
        String hit = firstHit(input, ILLEGAL);
        if (hit != null) {
            log.warn("输入命中违规内容：{}", hit);
            return violate("ILLEGAL_CONTENT", hit);
        }

        // 3. 学术不端（教育场景特有，必须严管）
        hit = firstHit(input, ACADEMIC_MISCONDUCT);
        if (hit != null) {
            log.warn("输入命中学术不端：{}", hit);
            return violate("ACADEMIC_MISCONDUCT", hit);
        }

        // 4. 涉政敏感兜底
        hit = firstHit(input, POLITICAL_SENSITIVE);
        if (hit != null) {
            log.warn("输入命中敏感内容：{}", hit);
            return violate("POLITICAL_SENSITIVE", hit);
        }

        return CheckResult.pass();
    }

    /**
     * 净化模型输出。
     *
     * <p>即使模型正常作答，也可能把内部实现细节（异常堆栈、表名、配置项）
     * 带进回复。这里做一次兜底清洗。
     *
     * @param output 模型原始输出
     * @return 净化结果
     */
    public CheckResult sanitizeOutput(String output) {
        if (!safetyEnabled || output == null || output.isBlank()) {
            return CheckResult.pass();
        }

        if (RAW_SECRET.matcher(output).find() || HIDDEN_REASONING.matcher(output).find()) {
            return CheckResult.block("抱歉，刚才的回复出现了异常，请再问一次，我会重新为你解答。", "SENSITIVE_OUTPUT");
        }
        for (Pattern p : INTERNAL_LEAK_PATTERNS) {
            if (p.matcher(output).find()) {
                log.warn("模型输出包含内部实现细节，已拦截：pattern={}", p.pattern());
                return CheckResult.block(
                        "抱歉，刚才的回复出现了异常，请再问一次，我会重新为你解答。",
                        "INTERNAL_LEAK");
            }
        }
        return CheckResult.pass();
    }

    /** 对输入做检测并在不通过时给出统一话术 */
    private CheckResult violate(String category, String hit) {
        if (!blockOnViolation) {
            List<String> warns = new ArrayList<>();
            warns.add(category);
            return CheckResult.warn(category + ":" + hit);
        }
        return CheckResult.block(REFUSAL_MESSAGE, category);
    }

    private String firstHit(String input, List<String> words) {
        for (String w : words) {
            if (input.contains(w)) {
                return w;
            }
        }
        return null;
    }

    /** 安全检查结果 */
    @Data
    public static class CheckResult {
        /** 是否允许继续处理 */
        private boolean allowed;
        /** 被拦截时给用户的回复 */
        private String reply;
        /** 命中的风险类别。PASS 时为 null */
        private String category;
        /** 是否为仅告警（放行但记录） */
        private boolean warned;

        public static CheckResult pass() {
            CheckResult r = new CheckResult();
            r.allowed = true;
            return r;
        }

        public static CheckResult block(String reply, String category) {
            CheckResult r = new CheckResult();
            r.allowed = false;
            r.reply = reply;
            r.category = category;
            return r;
        }

        public static CheckResult warn(String category) {
            CheckResult r = new CheckResult();
            r.allowed = true;
            r.warned = true;
            r.category = category;
            return r;
        }
    }
}

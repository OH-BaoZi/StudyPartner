-- =====================================================
-- 语法训练材料种子数据
-- 说明：导入 learning_material 表，material_type = 'GRAMMAR'
-- 难度统一为 3（ReadingTool 处理 GRAMMAR 任务时按 difficulty=3 拉取）
-- =====================================================
SET NAMES utf8mb4;

INSERT INTO `learning_material`
(`title`, `material_type`, `content`, `difficulty`, `category`, `topic`, `tags`, `source`, `usage_count`, `is_published`) VALUES

('虚拟语气', 'GRAMMAR',
'虚拟语气（Subjunctive Mood）用于表达假设、愿望、建议等与事实相反或不太可能实现的情况。它是英语语法中的高频考点和难点。

一、if 条件句中的虚拟语气（三种基本形式）：
1. 与现在事实相反：if 从句用一般过去时（be 动词一律用 were），主句用 would/could/might + 动词原形。
   例：If I were you, I would accept the offer.（如果我是你，我会接受这个邀请。）
2. 与过去事实相反：if 从句用过去完成时（had done），主句用 would/could/might + have done。
   例：If you had come earlier, you would have met her.（如果你早点来，就见到她了。）
3. 与将来事实相反或可能性很小：if 从句用 should do / were to do，主句用 would + 动词原形。
   例：If it should rain tomorrow, we would stay at home.（万一明天下雨，我们就待在家里。）

二、省略 if 的倒装：当从句中有 were、had、should 时，可省略 if 并将这些词提前。
   例：Had I known the truth, I would have told you.（= If I had known the truth...）

三、suggest / insist / demand / require / recommend 等动词后的 that 从句，谓语用 (should) + 动词原形。
   例：The teacher suggested that he study harder.（老师建议他更努力学习。）

四、wish / as if / as though 后的从句同样使用虚拟语气，表达与事实相反的愿望或状态。
   例：I wish I were taller.（我希望我更高。）

记忆口诀：现在退一步（过去式）、过去退两步（过去完成）、将来用 should/were to。',
3, 'CET4', '语法', '["虚拟语气", "语法", "if条件句"]', 'English Learning', 0, 1),

('定语从句', 'GRAMMAR',
'定语从句（Attributive Clause）在句中修饰名词或代词，被修饰的词叫先行词，引导从句的词叫关系词。

一、关系代词：
1. who / whom 指人，who 作主语或宾语，whom 只作宾语。
   例：The man who is speaking is our teacher.（正在讲话的人是我们的老师。）
2. which 指物，作主语或宾语。
   例：This is the book which I bought yesterday.（这是我昨天买的书。）
3. that 既可指人也可指物，作主语或宾语，且常在以下情况中只能用 that：
   - 先行词被最高级、序数词修饰；先行词是 all、everything、nothing 等不定代词；
   - 先行词同时包含人和物。
4. whose 表示所属关系，作定语。
   例：I know the girl whose father is a doctor.（我认识那个父亲是医生的女孩。）

二、关系副词：
1. when 表时间，where 表地点，why 表原因，它们在从句中作状语。
   例：I will never forget the day when I first met her.

三、that 与 which 的区别要点：
   介词后只能用 which（不能用 that）；非限制性定语从句（有逗号）只能用 which/who，不能用 that。

四、非限制性定语从句：对先行词作补充说明，用逗号与主句隔开。
   例：He lives in Beijing, which is the capital of China.（他住在北京，北京是中国的首都。）

做题关键：先找先行词，判断指人还是指物，再看关系词在从句中作什么成分。',
3, 'CET4', '语法', '["定语从句", "语法", "关系词"]', 'English Learning', 0, 1),

('名词性从句', 'GRAMMAR',
'名词性从句（Noun Clause）在句中起名词作用，包括主语从句、宾语从句、表语从句和同位语从句四种。

一、引导词：
1. that：只起连接作用，不充当成分，在宾语从句中常可省略。
   例：He told me (that) he would come.
2. whether / if：表示"是否"，whether 可用于各种位置，if 一般只用于宾语从句。
   例：I wonder whether he will come.
3. 疑问词 what、who、which、when、where、why、how 等：既起连接作用，又在从句中充当成分。
   例：What he said is true.（主语从句）

二、主语从句：常用 it 作形式主语，把真正的主语从句放后面。
   例：It is important that we learn English well.（= That we learn English well is important.）

三、表语从句：跟在系动词（be、seem 等）之后。
   例：The reason why he was late is that he missed the bus.

四、同位语从句：对前面的抽象名词（idea、fact、news、suggestion 等）作解释说明。
   例：The news that our team won the game is exciting.

五、易错点：
   在主语从句、表语从句、同位语从句中，that 不能省略；whether 引导主语从句时不能用 if 替换；
   注意区分定语从句与同位语从句：同位语从句的 that 不充当成分。',
3, 'CET4', '语法', '["名词性从句", "语法", "宾语从句"]', 'English Learning', 0, 1),

('状语从句', 'GRAMMAR',
'状语从句（Adverbial Clause）在句中作状语，修饰主句的动词、形容词或副词，按意义可分为九类，重点掌握连词的辨析。

一、时间状语从句：常用 when、while、as、before、after、since、until、as soon as 等。
   注意：主句是将来时，时间状语从句用一般现在时表将来。
   例：I will call you as soon as I arrive.（我一到就给你打电话。）

二、条件状语从句：常用 if、unless、as long as 等，同样遵循"主将从现"。
   例：You will fail unless you work harder.（除非你更努力，否则会失败。）

三、原因状语从句：because、since、as 表示原因，语气依次减弱。
   例：He was late because he missed the bus.

四、结果状语从句：so...that...、such...that... 表示"如此……以至于"。
   例：He spoke so clearly that we all understood him.

五、让步状语从句：though、although、even if、even though 等，注意不能与 but 连用。
   例：Although he is young, he knows a lot.（他虽然年轻，但懂得很多。）

六、目的状语从句：so that、in order that 后常接情态动词。
   例：He got up early so that he could catch the train.

其余还有方式、地点、比较状语从句。做题时先判断主从句之间的逻辑关系，再选择正确的连词。',
3, 'CET4', '语法', '["状语从句", "语法", "连词"]', 'English Learning', 0, 1),

('非谓语动词', 'GRAMMAR',
'非谓语动词（Non-finite Verbs）包括动词不定式（to do）、动名词（doing）和分词（现在分词 doing、过去分词 done），它们在句中不能单独作谓语。

一、不定式 to do：表目的、将来。
   例：I came here to see you.（表目的）
   - 不定式可作主语（It is important to learn English.）、宾语（want to do）、宾语补足语等。

二、动名词 doing：表一般、习惯性动作。
   例：He enjoys listening to music.
   - 有些动词只接动名词：enjoy、finish、mind、avoid、consider、suggest、practise 等。
   - 有些动词只接不定式：want、hope、decide、plan、agree、promise 等。
   - 有些动词两者都可接但意义不同：remember to do（记得要做）vs remember doing（记得做过）。

三、分词：
1. 现在分词 doing 表主动、进行：the man speaking（正在说话的人）。
2. 过去分词 done 表被动、完成：the house built last year（去年建的房子）。

四、常见固定结构：
   - had better do / would rather do
   - look forward to doing（to 是介词）
   - be worth doing（值得做）
   - with + 宾语 + 分词：With the problem solved, we went home happily.

非谓语动词是高考和四六级的核心考点，关键在于判断主动/被动、进行/完成的逻辑关系。',
3, 'CET4', '语法', '["非谓语动词", "语法", "不定式", "动名词"]', 'English Learning', 0, 1),

('现在完成时', 'GRAMMAR',
'现在完成时（Present Perfect Tense）表示过去发生的动作对现在造成的影响或结果，或从过去持续到现在的状态。结构为 have/has + 过去分词。

一、基本用法：
1. 表示过去动作对现在的影响（常与 already、yet、just、ever、never 连用）。
   例：I have already finished my homework.（我已经做完作业了。）
2. 表示动作从过去一直持续到现在（常与 for + 时间段、since + 时间点连用）。
   例：They have lived here since 2010.（他们从2010年起就住在这里。）

二、时间标志词：
   already（已经）、yet（用于否定/疑问句）、just（刚刚）、ever、never、recently、so far、up to now、
   in the past few years、for two years、since 2010 等。

三、与一般过去时的区别：
   现在完成时强调"对现在的影响"，不与明确的过去时间（yesterday、last year、in 2010）连用；
   一般过去时只描述过去发生的动作，与现在无关。
   例：I have seen the film.（强调现在知道内容）
       I saw the film yesterday.（只说明昨天看了）

四、瞬间动词与延续性动词：
   瞬间动词（come、go、leave、buy、die 等）不能与 for + 时间段连用，需转换为延续性表达。
   buy → have；borrow → keep；leave → be away；die → be dead。
   例：He has been away for three days.（他已经离开三天了。）

五、特殊句型：
   This is the first time that + 现在完成时；It is + 时间段 + since + 一般过去时。',
3, 'CET4', '语法', '["时态", "现在完成时", "语法"]', 'English Learning', 0, 1),

('被动语态', 'GRAMMAR',
'被动语态（Passive Voice）表示主语是动作的承受者，结构为 be + 过去分词，时态由 be 动词体现。

一、各种时态的被动形式：
1. 一般现在时：am/is/are + done
   例：English is spoken all over the world.
2. 一般过去时：was/were + done
   例：The house was built in 1990.
3. 一般将来时：will be + done
   例：The work will be finished tomorrow.
4. 现在完成时：have/has been + done
   例：The bridge has been repaired.
5. 情态动词：can/must/should + be + done
   例：The plan should be carried out at once.

二、主动语态转被动语态的方法：
   把主动句的宾语变为主语，谓语改为 be + done，原主语用 by 引出（可省略）。
   例：He wrote the letter. → The letter was written (by him).

三、不能用被动语态的动词（不及物动词）：
   happen、appear、disappear、take place、belong to 等没有被动形式。
   例：The accident happened last night.（不能说 was happened）

四、主动形式表被动意义的动词：
   某些感官/系动词如 look、smell、taste、sound、feel，以及 sell、wash、write、read 等。
   例：The book sells well.（这本书卖得好。）

五、易错点：
   make/let/have 等使役动词和感官动词在被动语态中要恢复 to。
   例：He was made to work all day.（主动：They made him work all day.）',
3, 'CET6', '语法', '["被动语态", "语法", "语态"]', 'English Learning', 0, 1),

('倒装句', 'GRAMMAR',
'倒装句（Inversion）指把谓语或谓语的一部分放在主语之前。倒装分为完全倒装和部分倒装。

一、完全倒装：整个谓语动词置于主语之前，常见于 here、there、now、then 及表示方位的介词短语开头的句子。
   例：Here comes the bus.（公交车来了。）
       Under the tree sat an old man.（树下坐着一位老人。）
   注意：主语是代词时不倒装，如 Here you are.

二、部分倒装：把助动词、情态动词或 be 动词提到主语前，常见情形有：
1. 否定副词或短语置于句首：never、hardly、seldom、little、not、nowhere、by no means、in no way 等。
   例：Never have I seen such a beautiful place.
2. only + 状语置于句首。
   例：Only in this way can we solve the problem.
3. so...that / such...that 中 so/such 置于句首。
   例：So fast did he run that nobody could catch him.
4. not until 置于句首（主句倒装，从句不倒装）。
   例：Not until the rain stopped did he leave the room.
5. no sooner...than...、hardly...when... 表示"一……就……"（主句用过去完成时倒装）。
   例：Hardly had I reached the station when the train left.
6. so / neither / nor 表示"也/也不"。
   例：He can swim, and so can I.（我也会。）

三、as/though 引导让步状语从句的倒装：把表语或状语提前。
   例：Young as he is, he knows a lot.（尽管他年轻，却懂得很多。）

倒装的核心是识别"否定词、only、so/such"这些触发信号。',
3, 'CET6', '语法', '["倒装句", "语法", "部分倒装"]', 'English Learning', 0, 1),

('强调句', 'GRAMMAR',
'强调句（Emphatic Sentence）用来突出句子的某一成分，最常用的结构是 It is/was + 被强调部分 + that/who + 其余部分。

一、基本结构：
   It is/was + 被强调部分 + that/who + 句子剩余部分。
   强调人时可用 who，强调其他成分一律用 that。
   例：It was in the street that I met her yesterday.（强调地点状语）
       It was Tom who/that broke the window.（强调主语）

二、可强调的成分：
   主语、宾语、状语都可以被强调，但谓语动词不能用此结构强调（谓语用 do/does/did 强调）。
   例：I do like this book.（我确实喜欢这本书。）

三、判断技巧：去掉 It is/was 和 that/who 后，若剩余部分仍是一个完整句子，即为强调句。
   例：It was in the street that I met her. → 去掉后：I met her in the street.（完整）

四、与定语从句的区别：
   强调句的 that 前常是时间、地点、方式等状语，且去掉框架后句子完整；
   定语从句的 that 前是名词（先行词），that 在从句中充当成分。

五、not...until 的强调形式：
   It was not until ... that ...
   例：It was not until midnight that he came back.（直到半夜他才回来。）

六、疑问句形式的强调：
   Was it in the street that you met her?（你是在街上遇见她的吗？）',
3, 'CET6', '语法', '["强调句", "语法", "it is that"]', 'English Learning', 0, 1),

('主谓一致', 'GRAMMAR',
'主谓一致（Subject-Verb Agreement）指谓语动词的单复数形式要与主语保持一致，是英语语法的基础考点。

一、就近原则：谓语动词与最近的主语保持一致。
1. there be 句型：There is a book and two pens on the desk.
2. either...or...、neither...nor...、not only...but also...、or 连接的并列主语：
   例：Not only the students but also the teacher was surprised.

二、就远原则：谓语动词与最前面的主语一致。
   由 with、together with、along with、as well as、besides、except 等连接时，谓语看前面的主语。
   例：The teacher together with his students is going on a trip.

三、集体名词：
   family、team、class、committee 等，看作整体时用单数，强调成员个体时用复数。
   例：The committee is large.（整体）
       The committee are divided in their opinions.（成员个体）

四、特殊主语：
1. the number of + 复数名词 作主语，谓语用单数；a number of + 复数名词 用复数。
   例：The number of students is increasing. / A number of students are absent.
2. 不定代词 everyone、somebody、nothing 等作主语用单数。
3. 动名词、不定式、从句作主语，谓语用单数。
   例：Learning English well is important.
4. 表示时间、金钱、距离、重量的复数名词作主语，常看作整体用单数。
   例：Five dollars is enough.
5. the + 形容词（表一类人）用复数：the young、the rich。',
3, 'CET6', '语法', '["主谓一致", "语法", "就近原则"]', 'English Learning', 0, 1);

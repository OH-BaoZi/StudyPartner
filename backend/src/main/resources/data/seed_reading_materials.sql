-- =====================================================
-- 阅读理解训练材料种子数据
-- 说明：导入 learning_material 表，material_type = 'READING'
-- 难度统一为 3（ReadingTool 按 difficulty=3 拉取材料生成题目）
-- =====================================================
SET NAMES utf8mb4;

INSERT INTO `learning_material`
(`title`, `material_type`, `content`, `difficulty`, `category`, `topic`, `tags`, `source`, `usage_count`, `is_published`) VALUES

('The Rise of Smart Homes', 'READING',
'Over the past decade, the idea of a smart home has moved from science fiction to everyday reality. A smart home is a house in which appliances, lighting, heating and security systems are connected to the internet and can be controlled remotely, often through a smartphone or by voice.

The heart of a smart home is the central controller, which may be a dedicated device or simply an app on your phone. Through this controller, homeowners can adjust the temperature before arriving home, switch off lights they forgot to turn off, or check security cameras from the office. Many systems also learn from daily habits: after a few weeks, the house may begin to lower the heating automatically when everyone is asleep.

Supporters argue that smart homes save energy and money. By heating or cooling rooms only when they are occupied, families can reduce their bills significantly. Smart lighting that dims or switches off when nobody is in the room also cuts waste. For elderly people or those with disabilities, voice-controlled devices can make daily life safer and more independent.

However, the technology also raises concerns. All those connected devices collect large amounts of personal data, and weak security could allow hackers to enter a family''s network. Some users also find the systems complicated and expensive to set up. Despite these issues, the market continues to grow rapidly, and experts predict that most new homes will have some smart features within a few years.',
3, 'CET4', '科技', '["智能家居", "科技", "物联网"]', 'English Learning', 0, 1),

('The Value of Reading', 'READING',
'In an age of short videos and instant messages, many people worry that deep reading is disappearing. Yet research suggests that reading books and long articles remains one of the most effective ways to learn, to think clearly and to reduce stress.

When we read a book, our brains work hard to build pictures, follow arguments and remember details. This active process strengthens concentration and memory far more than passively watching a screen. Studies also show that regular readers tend to have larger vocabularies and better writing skills, because they absorb new words and sentence patterns naturally.

Reading fiction has a special benefit: it improves empathy. Following the thoughts and feelings of fictional characters teaches us to understand people who are different from ourselves. In one famous study, people who read literary fiction scored higher on tests of emotional intelligence than those who read non-fiction or nothing at all.

Reading also offers a cheap form of relaxation. Just six minutes of reading can slow the heart rate and ease muscle tension, making it more calming than listening to music or taking a walk, according to some researchers. The key is to choose material that genuinely interests you, so that reading feels like a pleasure rather than a duty. For those who struggle to find time, carrying a book and reading a few pages during short breaks can build a lasting habit.',
3, 'CET4', '教育', '["阅读", "教育", "学习方法"]', 'English Learning', 0, 1),

('Tackling Food Waste', 'READING',
'Every year, about one third of all the food produced for human consumption is thrown away. That is roughly 1.3 billion tons, enough to feed the world''s hungry many times over. Food waste is not only an ethical problem but also an environmental one: when wasted food rots in landfills, it releases methane, a powerful greenhouse gas.

Most food waste happens in two places: the home and the supply chain. In richer countries, consumers buy more than they need and throw away food that is still safe to eat, often because of confusing date labels. In poorer countries, food is often lost earlier, during harvesting, storage and transport, because of poor equipment and infrastructure.

The solutions are not complicated. Households can plan meals, write shopping lists and learn the difference between "best before" and "use by" dates. Supermarkets can sell imperfect-looking fruit and vegetables instead of rejecting them, and restaurants can offer smaller portions. Some cities now run programs that collect unsold food from shops and deliver it to charities.

Technology also has a role. Apps that connect consumers with discounted surplus food have become popular in many countries. Meanwhile, scientists are developing new packaging that keeps food fresh for longer. If governments, businesses and individuals all play their part, the problem of food waste, though huge, is one we can solve.',
3, 'CET4', '环保', '["食物浪费", "环保", "可持续"]', 'English Learning', 0, 1),

('Walking for Health', 'READING',
'Doctors often describe walking as the closest thing we have to a perfect exercise. It requires no special equipment, costs nothing, and can be done almost anywhere and at any age. Yet many people overlook it, believing that only intense workouts bring real benefits.

In fact, a brisk thirty-minute walk five times a week meets the standard recommendation for adult physical activity. Walking strengthens the heart, lowers blood pressure and helps control weight. It also reduces the risk of chronic diseases such as type 2 diabetes. Because it is a weight-bearing exercise, walking improves bone density and can protect against osteoporosis in later life.

The benefits are not only physical. A walk outdoors, especially in a park or by water, can lift mood and reduce anxiety. Some researchers believe that walking stimulates creative thinking, which is why great writers and scientists often took long walks to solve difficult problems. A short walk after a meal also helps digestion and steadies blood sugar levels.

Perhaps the best thing about walking is that it is easy to turn into a habit. You can walk to work, take the stairs, or simply go for a stroll during your lunch break. Starting small is the key: ten minutes a day is enough to begin, and the distance can grow as your fitness improves. Over time, this humble activity can transform both body and mind.',
3, 'CET4', '健康', '["健康", "运动", "生活方式"]', 'English Learning', 0, 1),

('The Story of the Internet', 'READING',
'The internet began modestly in the late 1960s as a project of the United States government. The goal was to build a network that could keep working even if part of it was damaged. The result, called ARPANET, connected just four university computers in 1969.

During the 1970s and 1980s, researchers developed the technical rules, or protocols, that allow different networks to talk to each other. The most important of these, TCP/IP, became the common language of the internet. At first, the network was used mainly by scientists and the military, and using it required technical skill.

Everything changed in the early 1990s with the invention of the World Wide Web by the British scientist Tim Berners-Lee. He created a simple way to link documents together and to view them through a browser. Almost overnight, the internet became easy for ordinary people to use. The number of websites exploded, and businesses rushed to get online.

Today the internet connects billions of people and devices around the world. It has transformed communication, shopping, education and entertainment. Yet its very success has created new challenges, including the spread of false information, threats to privacy and a digital divide between those who are connected and those who are not. The history of the internet is still being written.',
3, 'CET4', '科技', '["互联网", "科技", "历史"]', 'English Learning', 0, 1),

('Green Spaces in Cities', 'READING',
'As cities grow denser, the parks, gardens and tree-lined streets that make up urban green space are becoming more valuable than ever. City planners once treated green space as decoration; today they see it as essential infrastructure that supports public health and the environment.

The health benefits are well documented. People who live near parks exercise more, report lower levels of stress and are less likely to suffer from depression. Green spaces also encourage social contact, giving neighbours a place to meet and children a place to play. In hot summers, trees and grass cool the surrounding air, reducing the need for air conditioning and saving energy.

Green space helps cities adapt to climate change too. Trees absorb carbon dioxide and other pollutants, while parks and wetlands soak up rainwater and reduce the risk of flooding. A single mature tree can capture dozens of kilograms of pollutants each year.

However, green space is rarely distributed equally. Wealthier neighbourhoods tend to enjoy more parks, while poorer areas often lack trees and gardens. Some cities are now trying to close this gap by creating pocket parks on empty lots, planting trees along busy roads and turning old railway lines into walking paths. These small projects show that even crowded cities can find room for nature.',
3, 'CET6', '环保', '["城市绿化", "环保", "公共健康"]', 'English Learning', 0, 1),

('The Science of Sleep', 'READING',
'Sleep is not simply a period of rest; it is an active process during which the brain performs vital maintenance. Scientists now understand that getting enough good-quality sleep is as important to health as diet and exercise, yet millions of people treat it as a luxury they can do without.

While we sleep, the brain passes through several stages in a repeating cycle. During deep sleep, the body repairs tissues and strengthens the immune system. During the stage known as REM sleep, the brain processes emotions and converts short-term memories into long-term ones. This is why a good night''s sleep improves learning: students who sleep well after studying remember more than those who stay up late.

Chronic sleep loss has serious consequences. It weakens the immune system, increases the risk of heart disease and obesity, and impairs concentration and judgment. Drowsy driving, for example, is a major cause of road accidents. Lack of sleep also affects mood, making people irritable and more prone to anxiety.

To improve sleep, experts recommend keeping a regular schedule, avoiding screens before bed and making the bedroom cool, dark and quiet. Caffeine late in the day and heavy meals at night should also be avoided. For most adults, seven to nine hours is the target. In a world that praises busyness, learning to value sleep may be one of the healthiest choices we can make.',
3, 'CET6', '健康', '["睡眠", "健康", "科学"]', 'English Learning', 0, 1),

('Understanding the Gig Economy', 'READING',
'The gig economy refers to a labour market in which people work as independent contractors on short-term, flexible jobs rather than as permanent employees. A driver for a ride-hailing app, a designer hired for one project, or a courier delivering meals are all examples of gig workers.

For many people, the appeal is freedom. Gig work allows individuals to choose when and how much they work, which suits students, parents and those seeking a second income. It can also lower barriers to entry: anyone with a phone and a car can start earning quickly, without lengthy job applications.

But the gig economy has a less attractive side. Because gig workers are usually classified as independent contractors rather than employees, they often lack the protections that permanent staff enjoy, such as paid sick leave, pensions and unemployment insurance. Their income can be unpredictable, and they must pay for their own equipment and taxes. Some studies show that, after costs, many gig workers earn less than minimum wage.

Governments around the world are struggling to catch up. Some have introduced laws requiring platforms to treat certain workers as employees, while others have created new categories of worker with partial protections. As technology continues to reshape work, finding a fair balance between flexibility and security will be one of the great policy challenges of our time.',
3, 'CET6', '经济', '["零工经济", "就业", "经济"]', 'English Learning', 0, 1),

('Protecting Cultural Heritage', 'READING',
'Cultural heritage includes the monuments, buildings, crafts, languages and traditions that a community passes from one generation to the next. It gives people a sense of identity and connects them to their history. Yet around the world, this heritage is disappearing at an alarming rate.

The threats are many. Wars and armed conflict have destroyed priceless monuments in the Middle East and elsewhere. Rapid urban development has led to the demolition of historic neighbourhoods to make way for modern buildings. Climate change is damaging ancient structures through flooding, rising seas and extreme weather. In some places, tourism, though it brings money, wears down fragile sites through the sheer number of visitors.

Preserving heritage is not simply about saving old stones. It can support local economies through tourism and keep traditional skills alive. When a language dies, an entire way of seeing the world is lost with it. That is why organisations such as UNESCO work to identify and protect sites of outstanding value.

Individuals can help too. Visiting heritage sites responsibly, supporting local craftspeople, and simply learning about the history around us all make a difference. The past, once gone, cannot be rebuilt; but with care and respect, we can pass it on intact to the future.',
3, 'CET6', '文化', '["文化遗产", "文化", "保护"]', 'English Learning', 0, 1),

('The Promise of Space Exploration', 'READING',
'For decades, space exploration was the domain of a few powerful nations. Today, however, a new space race is underway, this time involving private companies as well as governments. Rockets are cheaper and more reliable than ever, and space is opening up to business and tourism as well as science.

Why do we explore space? The practical benefits are already all around us. Satellites provide weather forecasts, navigation, television and global communications. Technologies developed for space missions, from memory foam to water filters, have found everyday uses on Earth. Looking outward also satisfies a deeper human curiosity about our place in the universe.

The next frontier is more ambitious. Missions are planned to return humans to the Moon and, eventually, to reach Mars. Scientists search for signs of life on distant planets and study asteroids that could one day be mined for valuable materials. Space telescopes peer back billions of years to the birth of galaxies.

Yet space exploration is expensive and risky, and critics ask whether the money would be better spent solving problems on Earth. Supporters reply that the two goals are not opposed, since space technology often helps us monitor and protect our own planet. As costs fall and access widens, space is likely to shape the coming century as profoundly as the oceans shaped earlier ages of discovery.',
3, 'CET6', '科技', '["太空探索", "科技", "航天"]', 'English Learning', 0, 1);

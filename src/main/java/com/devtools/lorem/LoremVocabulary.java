package com.devtools.lorem;

import java.util.List;

public final class LoremVocabulary {

    private LoremVocabulary() {
    }

    private static final List<String> ZH_VOCAB = List.of(
            "天地", "日月", "星辰", "风云", "山川", "河流", "草木", "花鸟",
            "春夏秋冬", "东西南北", "上下左右", "前后左右", "高低远近",
            "光明", "黑暗", "温暖", "寒冷", "湿润", "干燥",
            "高山", "流水", "清风", "明月", "朝阳", "晚霞",
            "森林", "草原", "沙漠", "海洋", "天空", "大地",
            "历史", "文化", "传统", "现代", "未来", "现在",
            "思想", "感情", "意志", "行为", "语言", "行动",
            "艺术", "科学", "哲学", "文学", "音乐", "绘画",
            "人类", "社会", "国家", "民族", "家庭", "个人",
            "和平", "战争", "繁荣", "衰落", "进步", "退步",
            "智慧", "愚昧", "善良", "邪恶", "美丽", "丑陋",
            "真实", "虚假", "诚实", "欺骗", "勇敢", "懦弱",
            "勤奋", "懒惰", "谦虚", "骄傲", "简朴", "奢华",
            "快乐", "悲伤", "愤怒", "恐惧", "希望", "绝望",
            "成功", "失败", "开始", "结束", "出生", "死亡",
            "建设", "破坏", "创造", "毁灭", "收获", "播种",
            "道路", "桥梁", "建筑", "交通工具", "通讯工具",
            "书籍", "文字", "语言", "知识", "经验", "记忆",
            "时间", "空间", "距离", "速度", "质量", "数量",
            "颜色", "形状", "大小", "轻重", "软硬", "冷热",
            "甜苦", "酸辣", "香臭", "美丑", "好坏", "是非",
            "黑白", "红绿", "蓝黄", "青紫", "橙棕", "灰白",
            "方圆", "三角", "长方", "椭圆", "球形", "锥形",
            "动静", "快慢", "强弱", "软硬", "松紧", "疏密",
            "虚实", "真假", "有无", "生死", "进退", "攻守",
            "问答", "读写", "听说", "讨论", "思考", "决策",
            "领导", "跟随", "合作", "竞争", "朋友", "敌人",
            "父母", "子女", "兄弟", "姐妹", "夫妻", "亲戚",
            "老师", "学生", "医生", "病人", "法官", "罪犯",
            "工厂", "商店", "学校", "医院", "政府", "军队",
            "城市", "乡村", "街道", "广场", "公园", "花园"
    );

    private static final List<String> EN_VOCAB = List.of(
            "lorem", "ipsum", "dolor", "sit", "amet", "consectetur",
            "adipiscing", "elit", "sed", "do", "eiusmod", "tempor",
            "incididunt", "ut", "labore", "et", "dolore", "magna",
            "aliqua", "enim", "ad", "minim", "veniam", "quis",
            "nostrud", "exercitation", "ullamco", "laboris", "nisi",
            "aliquip", "ex", "ea", "commodo", "consequat", "duis",
            "aute", "irure", "in", "reprehenderit", "voluptate",
            "velit", "esse", "cillum", "fugiat", "nulla", "pariatur",
            "excepteur", "sint", "occaecat", "cupidatat", "non",
            "proident", "sunt", "in", "culpa", "qui", "officia",
            "deserunt", "mollit", "anim", "id", "est", "laborum",
            "the", "and", "for", "with", "from", "this", "that",
            "have", "had", "has", "will", "would", "could", "should",
            "may", "might", "must", "shall", "can", "need", "dare",
            "used", "ought", "is", "are", "was", "were", "be",
            "been", "being", "have", "has", "had", "do", "does",
            "did", "make", "made", "makes", "making", "take", "took",
            "taken", "taking", "give", "gave", "given", "giving",
            "go", "went", "gone", "going", "come", "came", "come",
            "coming", "get", "got", "gotten", "getting", "see",
            "saw", "seen", "seeing", "know", "knew", "known",
            "knowing", "think", "thought", "thinking", "want",
            "wanted", "wanting", "use", "used", "using", "find",
            "found", "finding", "tell", "told", "telling", "ask",
            "asked", "asking", "work", "worked", "working", "seem",
            "seemed", "seeming", "feel", "felt", "feeling", "try",
            "tried", "trying", "leave", "left", "leaving", "call",
            "called", "calling", "become", "became", "becoming",
            "show", "showed", "shown", "showing", "people", "world",
            "time", "year", "day", "way", "man", "thing", "woman",
            "life", "child", "world", "school", "state", "family",
            "student", "group", "country", "problem", "hand", "part",
            "place", "case", "week", "company", "system", "program",
            "question", "work", "government", "number", "night", "point",
            "home", "water", "room", "mother", "area", "money", "story",
            "fact", "month", "lot", "right", "study", "book", "eye",
            "job", "word", "business", "issue", "side", "kind", "head",
            "house", "service", "friend", "father", "power", "hour",
            "game", "line", "end", "member", "law", "car", "city",
            "community", "name", "president", "team", "minute", "idea",
            "kid", "body", "information", "back", "parent", "face",
            "others", "level", "office", "door", "health", "person",
            "art", "war", "history", "party", "result", "change", "morning",
            "reason", "research", "girl", "guy", "moment", "air", "teacher",
            "force", "education"
    );

    public static List<String> getVocabulary(LoremLanguage language) {
        return switch (language) {
            case ZH -> ZH_VOCAB;
            case EN -> EN_VOCAB;
        };
    }

    public static int getMaxVocabSize(LoremLanguage language) {
        return getVocabulary(language).size();
    }
}

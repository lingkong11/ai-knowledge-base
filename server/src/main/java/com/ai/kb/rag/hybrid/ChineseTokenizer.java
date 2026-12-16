package com.ai.kb.rag.hybrid;

import java.util.ArrayList;
import java.util.List;

/**
 * 轻量中文分词器：字符 bigram（相邻两字）+ 英文/数字整段。
 *
 * <p>为什么不用 IK / jieba？
 * 1) 零依赖、离线可跑，适合教学与单元测试；
 * 2) BM25 与向量侧共用同一套 token，变量唯一、便于对比两种召回的差异；
 * 3) 生产可替换为专业分词器，但算法层不动——这正是"分层解耦"的价值。
 */
public final class ChineseTokenizer {

    private ChineseTokenizer() {}

    /**
     * 把文本切成 token 列表。
     * "住宿费" → ["住宿","宿费"]；"VIP3" 作为一个整段 token。
     */
    public static List<String> tokenize(String text) {
        if (text == null || text.isEmpty()) return List.of();
        String s = text.toLowerCase().replaceAll("\\s+", "");
        List<String> tokens = new ArrayList<>();
        StringBuilder ascii = new StringBuilder();
        for (int i = 0; i < s.length(); ) {
            char c = s.charAt(i);
            if (c < 128 && Character.isLetterOrDigit(c)) {          // 英文/数字：连续整段
                while (i < s.length() && s.charAt(i) < 128 && Character.isLetterOrDigit(s.charAt(i))) {
                    ascii.append(s.charAt(i));
                    i++;
                }
                tokens.add(ascii.toString());
                ascii.setLength(0);
            } else {
                if (i < s.length() - 1) {
                    char n = s.charAt(i + 1);
                    if (!(n < 128 && Character.isLetterOrDigit(n))) {
                        tokens.add(s.substring(i, i + 2));            // 中文 bigram
                    }
                }
                i++;
            }
        }
        return tokens;
    }
}

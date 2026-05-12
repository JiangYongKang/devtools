package com.devtools.lorem;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.springframework.stereotype.Service;

@Service
public class LoremService {

    private static final String ERROR_CODE_INVALID_PARAMETER = "INVALID_PARAMETER";
    private static final String ERROR_CODE_MUTUALLY_EXCLUSIVE = "MUTUALLY_EXCLUSIVE";
    private static final String ERROR_CODE_EXCEEDS_LIMIT = "EXCEEDS_LIMIT";

    private static final int MIN_PARAGRAPH_COUNT = 1;
    private static final int MAX_PARAGRAPH_COUNT = 100;
    private static final int MIN_CHARS_PER_PARAGRAPH = 10;
    private static final int MAX_CHARS_PER_PARAGRAPH = 5000;
    private static final int MIN_VOCAB_SIZE = 1;

    /**
     * 按段落数生成假文。
     * 
     * 字数统计定义：
     * - CHARS_ONLY: 仅统计非空格字符
     * - CHARS_WITH_SPACES: 统计所有字符（含空格和分隔符）
     * 
     * 种子哈希稳定性：
     * - 使用 java.util.Random 作为确定性伪随机数生成器
     * - 相同种子和参数下输出完全一致
     * - 词表索引通过 nextInt 顺序生成，无随机性偏离
     * 
     * 最坏生成时间与输出长度阶数：
     * - 时间复杂度：O(n)，其中 n 为输出字符数
     * - 空间复杂度：O(n)，用于构建输出字符串
     * 
     * 线程安全：
     * - 所有方法无状态，可在多线程环境下并发调用
     * - 每次调用创建新的 Random 实例，不共享状态
     * 
     * 构建器复用：
     * - 每次调用创建新的 StringBuilder，不复用构建器实例
     * 
     * 词表轮换与重复抑制策略：
     * - 词表按请求 vocabSize 进行前 N 项切片
     * - 采用随机索引选择词语，不做显式重复抑制
     * - 相同种子下词序可复现
     * 
     * @param request 生成请求参数
     * @return 生成结果
     */
    public LoremResult generateByParagraphs(LoremRequest request) {
        validateGenerateByParagraphsRequest(request);

        int paragraphCount = request.paragraphCountOrDefault();
        int charsPerParagraph = request.charsPerParagraphOrDefault();
        LoremLanguage language = request.languageOrDefault();
        LoremCountMode countMode = request.countModeOrDefault();
        boolean includeTitle = request.includeTitleOrDefault();
        String separator = request.separatorOrDefault();

        Random random = createRandom(request.seed());
        List<String> vocab = getEffectiveVocab(language, request.vocabSize());

        List<String> paragraphs = new ArrayList<>();
        int totalChars = 0;
        int charsCounted = 0;

        if (includeTitle) {
            String title = generateTitle(random, vocab, language);
            paragraphs.add(title);
            totalChars += title.length();
            charsCounted += countChars(title, countMode);
        }

        for (int i = 0; i < paragraphCount; i++) {
            String paragraph = generateParagraph(random, vocab, charsPerParagraph, countMode, language);
            paragraphs.add(paragraph);
            totalChars += paragraph.length();
            charsCounted += countChars(paragraph, countMode);
        }

        String text = String.join(separator, paragraphs);
        totalChars = text.length();
        charsCounted = countChars(text, countMode);

        return new LoremResult(text, paragraphCount, totalChars, charsCounted, language, countMode);
    }

    /**
     * 按总字数生成假文。
     * 
     * 字数统计定义：
     * - CHARS_ONLY: 仅统计非空格字符
     * - CHARS_WITH_SPACES: 统计所有字符（含空格和分隔符）
     * 
     * 种子哈希稳定性：
     * - 使用 java.util.Random 作为确定性伪随机数生成器
     * - 相同种子和参数下输出完全一致
     * 
     * 最坏生成时间与输出长度阶数：
     * - 时间复杂度：O(n)，其中 n 为输出字符数
     * - 空间复杂度：O(n)，用于构建输出字符串
     * 
     * 线程安全：
     * - 所有方法无状态，可在多线程环境下并发调用
     * 
     * 构建器复用：
     * - 每次调用创建新的 StringBuilder
     * 
     * 词表轮换与重复抑制策略：
     * - 词表按请求 vocabSize 进行前 N 项切片
     * - 采用随机索引选择词语
     * 
     * @param request 生成请求参数
     * @return 生成结果
     */
    public LoremResult generateByTotalChars(LoremRequest request) {
        validateGenerateByTotalCharsRequest(request);

        int targetTotalChars = request.totalChars();
        LoremLanguage language = request.languageOrDefault();
        LoremCountMode countMode = request.countModeOrDefault();
        boolean includeTitle = request.includeTitleOrDefault();
        String separator = request.separatorOrDefault();

        Random random = createRandom(request.seed());
        List<String> vocab = getEffectiveVocab(language, request.vocabSize());

        List<String> paragraphs = new ArrayList<>();
        int currentChars = 0;

        if (includeTitle) {
            String title = generateTitle(random, vocab, language);
            int titleCountedChars = countChars(title, countMode);
            int separatorCountedChars = countChars(separator, countMode);
            
            if (titleCountedChars + separatorCountedChars > targetTotalChars) {
                throw new LoremException(
                        ERROR_CODE_EXCEEDS_LIMIT,
                        "Total chars " + targetTotalChars + " is too small to include title"
                );
            }
            
            paragraphs.add(title);
            currentChars += titleCountedChars + separatorCountedChars;
        }

        int remainingChars = targetTotalChars - currentChars;

        int estimatedParagraphs = Math.max(1, remainingChars / Math.max(MIN_CHARS_PER_PARAGRAPH, 100));
        int charsPerPara = remainingChars / estimatedParagraphs;
        charsPerPara = Math.max(MIN_CHARS_PER_PARAGRAPH, Math.min(charsPerPara, MAX_CHARS_PER_PARAGRAPH));

        while (remainingChars > 0) {
            int targetParaChars = Math.min(charsPerPara, remainingChars);
            if (targetParaChars < MIN_CHARS_PER_PARAGRAPH && !paragraphs.isEmpty()) {
                String lastPara = paragraphs.get(paragraphs.size() - 1);
                int extraNeeded = MIN_CHARS_PER_PARAGRAPH - targetParaChars;
                if (countChars(lastPara, countMode) > extraNeeded) {
                    targetParaChars = MIN_CHARS_PER_PARAGRAPH;
                }
            }
            
            String paragraph = generateParagraph(random, vocab, targetParaChars, countMode, language);
            paragraphs.add(paragraph);
            remainingChars -= countChars(paragraph, countMode);
            
            if (remainingChars > 0) {
                remainingChars -= countChars(separator, countMode);
            }
        }

        String text = String.join(separator, paragraphs);
        int finalCounted = countChars(text, countMode);

        int actualParagraphs = includeTitle ? paragraphs.size() - 1 : paragraphs.size();

        return new LoremResult(text, actualParagraphs, text.length(), finalCounted, language, countMode);
    }

    private void validateGenerateByParagraphsRequest(LoremRequest request) {
        if (request == null) {
            throw new LoremException(ERROR_CODE_INVALID_PARAMETER, "Request cannot be null");
        }

        if (request.totalChars() != null) {
            throw new LoremException(
                    ERROR_CODE_MUTUALLY_EXCLUSIVE,
                    "Cannot specify totalChars when generating by paragraphs"
            );
        }

        int paragraphCount = request.paragraphCountOrDefault();
        int charsPerParagraph = request.charsPerParagraphOrDefault();
        int maxTotalChars = request.maxTotalCharsOrDefault();

        if (paragraphCount < MIN_PARAGRAPH_COUNT || paragraphCount > MAX_PARAGRAPH_COUNT) {
            throw new LoremException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "Paragraph count must be between " + MIN_PARAGRAPH_COUNT + " and " + MAX_PARAGRAPH_COUNT
            );
        }

        if (charsPerParagraph < MIN_CHARS_PER_PARAGRAPH || charsPerParagraph > MAX_CHARS_PER_PARAGRAPH) {
            throw new LoremException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "Chars per paragraph must be between " + MIN_CHARS_PER_PARAGRAPH + " and " + MAX_CHARS_PER_PARAGRAPH
            );
        }

        int estimatedTotal = paragraphCount * charsPerParagraph;
        if (estimatedTotal > maxTotalChars) {
            throw new LoremException(
                    ERROR_CODE_EXCEEDS_LIMIT,
                    "Estimated total chars " + estimatedTotal + " exceeds max limit " + maxTotalChars
            );
        }

        validateVocabSize(request.vocabSize(), request.languageOrDefault());
    }

    private void validateGenerateByTotalCharsRequest(LoremRequest request) {
        if (request == null) {
            throw new LoremException(ERROR_CODE_INVALID_PARAMETER, "Request cannot be null");
        }

        if (request.paragraphCount() != null) {
            throw new LoremException(
                    ERROR_CODE_MUTUALLY_EXCLUSIVE,
                    "Cannot specify paragraphCount when generating by total chars"
            );
        }

        if (request.charsPerParagraph() != null) {
            throw new LoremException(
                    ERROR_CODE_MUTUALLY_EXCLUSIVE,
                    "Cannot specify charsPerParagraph when generating by total chars"
            );
        }

        Integer totalChars = request.totalChars();
        if (totalChars == null) {
            throw new LoremException(ERROR_CODE_INVALID_PARAMETER, "totalChars is required for this mode");
        }

        int maxTotalChars = request.maxTotalCharsOrDefault();

        if (totalChars < MIN_CHARS_PER_PARAGRAPH) {
            throw new LoremException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "Total chars must be at least " + MIN_CHARS_PER_PARAGRAPH
            );
        }

        if (totalChars > maxTotalChars) {
            throw new LoremException(
                    ERROR_CODE_EXCEEDS_LIMIT,
                    "Total chars " + totalChars + " exceeds max limit " + maxTotalChars
            );
        }

        validateVocabSize(request.vocabSize(), request.languageOrDefault());
    }

    private void validateVocabSize(Integer vocabSize, LoremLanguage language) {
        if (vocabSize == null) {
            return;
        }

        int maxVocab = LoremVocabulary.getMaxVocabSize(language);
        if (vocabSize < MIN_VOCAB_SIZE || vocabSize > maxVocab) {
            throw new LoremException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "Vocab size must be between " + MIN_VOCAB_SIZE + " and " + maxVocab + " for " + language
            );
        }
    }

    private Random createRandom(Long seed) {
        if (seed != null) {
            return new Random(seed);
        }
        return new Random();
    }

    private List<String> getEffectiveVocab(LoremLanguage language, Integer vocabSize) {
        List<String> fullVocab = LoremVocabulary.getVocabulary(language);
        if (vocabSize == null || vocabSize >= fullVocab.size()) {
            return fullVocab;
        }
        return fullVocab.subList(0, vocabSize);
    }

    private String generateTitle(Random random, List<String> vocab, LoremLanguage language) {
        int wordCount = 2 + random.nextInt(3);
        StringBuilder sb = new StringBuilder();
        
        for (int i = 0; i < wordCount; i++) {
            String word = vocab.get(random.nextInt(vocab.size()));
            if (language == LoremLanguage.EN) {
                if (i == 0) {
                    sb.append(Character.toUpperCase(word.charAt(0)));
                    sb.append(word.substring(1).toLowerCase());
                } else {
                    sb.append(" ").append(word.toLowerCase());
                }
            } else {
                sb.append(word);
            }
        }
        
        return sb.toString();
    }

    private String generateParagraph(Random random, List<String> vocab, int targetChars, LoremCountMode countMode, LoremLanguage language) {
        StringBuilder sb = new StringBuilder();
        int currentCounted = 0;
        boolean firstWord = true;

        while (currentCounted < targetChars) {
            String word = vocab.get(random.nextInt(vocab.size()));
            int wordCounted = countChars(word, countMode);
            
            if (language == LoremLanguage.EN) {
                if (!firstWord) {
                    String space = " ";
                    int spaceCounted = countChars(space, countMode);
                    if (currentCounted + spaceCounted + wordCounted <= targetChars) {
                        sb.append(space);
                        currentCounted += spaceCounted;
                    } else {
                        break;
                    }
                }
                
                if (firstWord) {
                    word = Character.toUpperCase(word.charAt(0)) + word.substring(1).toLowerCase();
                    firstWord = false;
                } else {
                    word = word.toLowerCase();
                }
            }

            if (currentCounted + wordCounted <= targetChars) {
                sb.append(word);
                currentCounted += wordCounted;
                
                if (shouldAddPunctuation(random, sb.length(), language)) {
                    String punctuation = getPunctuation(random, language);
                    int punctCounted = countChars(punctuation, countMode);
                    if (currentCounted + punctCounted <= targetChars) {
                        sb.append(punctuation);
                        currentCounted += punctCounted;
                        firstWord = language == LoremLanguage.EN;
                    }
                }
            } else {
                break;
            }
        }

        String result = sb.toString();
        if (language == LoremLanguage.EN && !result.isEmpty()) {
            char last = result.charAt(result.length() - 1);
            if (last != '.' && last != '!' && last != '?') {
                result = result + ".";
            }
        }

        return result;
    }

    private boolean shouldAddPunctuation(Random random, int currentLength, LoremLanguage language) {
        if (currentLength < 10) {
            return false;
        }
        if (language == LoremLanguage.EN) {
            return random.nextDouble() < 0.15;
        }
        return random.nextDouble() < 0.2;
    }

    private String getPunctuation(Random random, LoremLanguage language) {
        if (language == LoremLanguage.EN) {
            double r = random.nextDouble();
            if (r < 0.7) return ".";
            if (r < 0.85) return ",";
            if (r < 0.95) return ";";
            return "!";
        } else {
            double r = random.nextDouble();
            if (r < 0.5) return "。";
            if (r < 0.8) return "，";
            if (r < 0.95) return "；";
            return "！";
        }
    }

    private int countChars(String text, LoremCountMode mode) {
        if (mode == LoremCountMode.CHARS_WITH_SPACES) {
            return text.length();
        }
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isWhitespace(text.charAt(i))) {
                count++;
            }
        }
        return count;
    }
}

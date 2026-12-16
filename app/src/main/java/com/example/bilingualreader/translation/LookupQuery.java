package com.example.bilingualreader.translation;

import com.example.bilingualreader.contract.model.*;
import com.example.bilingualreader.contract.translation.*;
import java.util.*;

/** Pure request assembly for transient homepage queries, without any persistence. */
public final class LookupQuery {
  private LookupQuery() {}

  public static final int AUTO = 0, EN_TO_ZH = 1, ZH_TO_EN = 2, ZH_TO_JA = 3, ZH_TO_KO = 4, JA_TO_ZH = 5, KO_TO_ZH = 6;

  public static String source(String text, int direction) throws AppException {
    if (text == null || text.codePoints().allMatch(Character::isWhitespace))
      throw invalid("请输入需要翻译的单词、短语或句子");
    if (text.codePointCount(0, text.length()) > 4000) throw invalid("最多可查询 4000 个字符，请缩短内容");
    if (direction == EN_TO_ZH) return "en";
    if (direction == ZH_TO_EN || direction == ZH_TO_JA || direction == ZH_TO_KO) return "zh-CN";
    if (direction == JA_TO_ZH) return "ja";
    if (direction == KO_TO_ZH) return "ko";
    if (direction != AUTO) throw invalid("请选择有效的翻译方向");
    if (text.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HANGUL))
      return "ko";
    if (text.codePoints().mapToObj(Character.UnicodeScript::of)
        .anyMatch(script -> script == Character.UnicodeScript.HIRAGANA || script == Character.UnicodeScript.KATAKANA))
      return "ja";
    if (text.codePoints()
        .anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN))
      return "zh-CN";
    if (text.codePoints()
        .anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN)) return "en";
    throw invalid("暂时无法判断方向，请输入中文、英文、日文或韩文，或手动选择方向");
  }

  public static TranslationBatchRequest request(String text, int direction) throws AppException {
    String source = source(text, direction), id = "lookup:" + UUID.randomUUID();
    return new TranslationBatchRequest(
        id,
        UUID.randomUUID().toString(),
        source,
        direction == ZH_TO_JA ? "ja" : direction == ZH_TO_KO ? "ko" : "zh-CN".equals(source) ? "en" : "zh-CN",
        Collections.singletonList(
            new TranslationInput(id, TranslationValidation.sha256(text), text)),
        isDictionaryWord(text, source) ? TranslationBatchRequest.Purpose.DICTIONARY : TranslationBatchRequest.Purpose.GENERAL);
  }

  public static int searchDirection(String text, int selectedLanguage) throws AppException {
    switch (source(text, AUTO)) {
      case "zh-CN":
        if (selectedLanguage == JA_TO_ZH) return ZH_TO_JA;
        if (selectedLanguage == KO_TO_ZH) return ZH_TO_KO;
        return ZH_TO_EN;
      case "ja": return JA_TO_ZH;
      case "ko": return KO_TO_ZH;
      default: return EN_TO_ZH;
    }
  }

  public static boolean isDictionaryWord(String text,String source) {
    return "en".equals(source) && text.trim().length()<=64
        && text.trim().matches("[A-Za-z]+(?:[-'][A-Za-z]+)*");
  }

  public static String translate(TranslationService service, TranslationBatchRequest request)
      throws AppException {
    TranslationBatchResult result =
        TranslationValidation.validateResult(request, service.translate(request));
    TranslationOutput output = result.getItems().get(0);
    if (output.getStatus() != TranslationStatus.SUCCESS)
      throw new AppException(ErrorCode.TRANSLATION_FAILED, "查询失败，请稍后重试", true);
    return output.getTranslatedText();
  }

  private static AppException invalid(String message) {
    return new AppException(ErrorCode.INVALID_RESPONSE, message, false);
  }
}

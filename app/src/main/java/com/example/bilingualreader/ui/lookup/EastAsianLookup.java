package com.example.bilingualreader.ui.lookup;

import com.atilika.kuromoji.ipadic.Token;
import com.atilika.kuromoji.ipadic.Tokenizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.openkoreantext.processor.KoreanTokenJava;
import org.openkoreantext.processor.OpenKoreanTextProcessorJava;

final class EastAsianLookup {
  private static final class Japanese {
    static final Tokenizer TOKENIZER = new Tokenizer();
  }

  static final class Candidate {
    final String surface;
    final String headword;

    Candidate(String surface, String headword) {
      this.surface = surface;
      this.headword = headword;
    }
  }

  static List<Candidate> analyze(String text, String language) {
    Map<String, Candidate> candidates = new LinkedHashMap<>();
    if ("ja".equals(language)) {
      for (Token token : Japanese.TOKENIZER.tokenize(text)) {
        if (!token.getPartOfSpeechLevel1().matches("名詞|動詞|形容詞|副詞|連体詞|接続詞|感動詞")) continue;
        String base = token.getBaseForm();
        String headword = base == null || base.isEmpty() || "*".equals(base) ? token.getSurface() : base;
        candidates.putIfAbsent(headword, new Candidate(token.getSurface(), headword));
      }
    } else {
      for (KoreanTokenJava token : OpenKoreanTextProcessorJava.tokensToJavaKoreanTokenList(
          OpenKoreanTextProcessorJava.tokenize(text))) {
        if (!token.getPos().toString().matches("Noun|ProperNoun|Verb|Adjective|Adverb|Determiner|Exclamation")) continue;
        String stem = token.getStem();
        String headword = stem == null || stem.isEmpty() ? token.getText() : stem;
        candidates.putIfAbsent(headword, new Candidate(token.getText(), headword));
      }
    }
    return new ArrayList<>(candidates.values());
  }

  static boolean preferCandidates(String input, List<Candidate> candidates) {
    return candidates.size() == 1 && input.codePointCount(0, input.length()) <= 16
        && !input.matches("(?s).*[。！？.!?\\s].*");
  }
}

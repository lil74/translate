package com.example.bilingualreader.ui.lookup;

import static org.junit.Assert.*;

import com.example.bilingualreader.translation.LookupQuery;
import java.util.List;
import org.junit.Test;

public final class EastAsianLookupTest {
  @Test public void japanesePolitePast() { assertHeadword("食べました", "ja", "食べる"); }
  @Test public void koreanPolitePast() { assertHeadword("먹었어요", "ko", "먹다"); }
  @Test public void koreanPlaceParticle() { assertHeadword("서울에서", "ko", "서울"); }
  @Test public void japaneseKanjiUsesExplicitLanguage() throws Exception {
    assertHeadword("東京", LookupQuery.source("東京", LookupQuery.JA_TO_ZH), "東京");
  }
  @Test public void sentenceKeepsCandidatesButPrioritizesTranslation() {
    String sentence = "東京で寿司を食べました。";
    List<EastAsianLookup.Candidate> candidates = EastAsianLookup.analyze(sentence, "ja");
    assertTrue(candidates.stream().anyMatch(candidate -> "食べる".equals(candidate.headword)));
    assertFalse(EastAsianLookup.preferCandidates(sentence, candidates));
  }

  private static void assertHeadword(String text, String language, String headword) {
    List<EastAsianLookup.Candidate> candidates = EastAsianLookup.analyze(text, language);
    assertEquals(1, candidates.size());
    assertEquals(headword, candidates.get(0).headword);
    assertTrue(EastAsianLookup.preferCandidates(text, candidates));
  }
}

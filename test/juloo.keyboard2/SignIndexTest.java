package juloo.keyboard2;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class SignIndexTest
{
  static SignIndex load(String f) throws Exception
  {
    return new SignIndex(new String(Files.readAllBytes(new File("assets/" + f).toPath()), StandardCharsets.UTF_8));
  }

  static List<String> search(List<SignIndex> l, String q)
  {
    List<String> r = new ArrayList<String>();
    for (SignIndex.Match m : SignIndex.search(l, q, 300))
      r.add(m.index.sign(m.line));
    return r;
  }

  @Test public void assets() throws Exception
  {
    SignIndex signs = load("signs.txt"), kanji = load("kanji.txt");
    List<SignIndex> all = Arrays.asList(signs, kanji);
    assertEquals("Cuneiform", signs.sections().get(0).title);
    assertEquals(1, kanji.sections().size());
    assertTrue(kanji.count() > 20000);
    assertTrue(kanji._rare < 6000);
    for (SignIndex x : all)
      for (int i = 0; i < x.count(); i++)
      {
        String s = x.sign(i);
        assertEquals(s, 1, s.codePointCount(0, s.length()));
        assertNotNull(x.describe(i));
      }
    // sign, search
    String[][] cases = new String[][]{
      {"水", "water"}, {"水", "mizu"}, {"水", "みず"}, {"水", "ミズ"}, {"水", "shui"}, {"水", "shuǐ"}, {"水", "水"},
      {"山", "mountain"}, {"山", "yama"}, {"犬", "inu"}, {"狗", "dog"}, {"食", "eat"}, {"龙", "dragon"},
      {"学", "gaku"}, {"愛", "love"}, {"花", "flower"},
      {"𒈗", "lugal"}, {"𒈗", "king"}, {"𒀭", "god"}, {"𒀭", "dingir"},
      {"𓅃", "G5"}, {"𓋹", "ankh"}, {"𓋹", "life"}, {"𓆣", "scarab"}, {"𓃠", "cat"}, {"𓅃", "horus falcon"},
      {"♞", "black chess knight"}, {"☯", "yin yang"}, {"→", "rightwards arrow"}, {"★", "black star"},
      {"𝄞", "clef"}, {"♏", "scorpius"}, {"₺", "lira"}, {"ᚠ", "fehu"},
    };
    StringBuilder bad = new StringBuilder();
    for (String[] c : cases)
    {
      int i = search(all, c[1]).indexOf(c[0]);
      if (i < 0 || i >= 16) bad.append(c[1]).append(' ').append(c[0]).append(' ').append(i).append("; ");
    }
    assertEquals("", bad.toString());
    assertTrue(search(all, "birds").size() > 50);
    assertEquals(0, search(all, "xqzzt").size());
    assertEquals(0, search(all, "  ").size());
    assertEquals(0, search(all, "\t").size());
    assertEquals(-1, signs.find("x"));
    assertEquals("𒈗", signs.sign(signs.find("𒈗")));
    long t = System.nanoTime();
    for (String q : new String[]{ "a", "to", "sign", "e" }) search(all, q);
    assertTrue((System.nanoTime() - t) / 1000000 < 4000);
  }

  @Test public void romaji()
  {
    assertEquals("みず", SignIndex.romaji_to_hiragana("mizu"));
    assertEquals("がっこう", SignIndex.romaji_to_hiragana("gakkou"));
    assertEquals("しんぶん", SignIndex.romaji_to_hiragana("shinbun"));
    assertNull(SignIndex.romaji_to_hiragana("water"));
  }
}

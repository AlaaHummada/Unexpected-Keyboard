package juloo.keyboard2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Searchable list of signs, see [SignPickerView]. The source text has a line
    for each sign: "sign TAB readings TAB description". Lines starting with '#'
    start a section, which is not listed if it has no title. */
public final class SignIndex
{
  public static final class Section
  {
    public final String title;
    /** Lines [first] to [last] (excluded). */
    public final int first, last;
    Section(String t, int f, int l) { title = t; first = f; last = l; }
  }

  final String _raw;
  /** [_raw] made easier to search: same length, without accents and capitals
      and with hiragana instead of katakana. */
  final String _norm;
  final int[] _starts;
  int _count = 0;
  final List<Section> _sections = new ArrayList<Section>();
  /** Lines from here are not in a listed section: rare characters. */
  int _rare = Integer.MAX_VALUE;

  public SignIndex(String raw)
  {
    _raw = raw;
    char[] n = raw.toCharArray();
    int lines = 1;
    for (int i = 0; i < n.length; i++)
    {
      n[i] = normalize(n[i]);
      if (n[i] == '\n') lines++;
    }
    _norm = new String(n);
    _starts = new int[lines + 1];
    String title = null;
    int first = 0;
    for (int i = 0; i < raw.length();)
    {
      int end = raw.indexOf('\n', i);
      if (end < 0) end = raw.length();
      // The sign '#' itself would be followed by a tab
      if (raw.charAt(i) == '#' && !(i + 1 < end && raw.charAt(i + 1) == '\t'))
      {
        end_section(title, first);
        title = raw.substring(i + 1, end);
        first = _count;
        if (title.equals("")) _rare = _count;
      }
      else if (end > i)
        _starts[_count++] = i;
      i = end + 1;
    }
    end_section(title, first);
  }

  private void end_section(String title, int first)
  {
    if (title != null && !title.equals("") && _count > first)
      _sections.add(new Section(title, first, _count));
  }

  static final String ACCENTS = "āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜüńňǹḿ";
  static final String PLAIN = "aaaaeeeeiiiioooouuuuuuuuunnnm";

  static char normalize(char c)
  {
    if (c < 0x80)
      return (c >= 'A' && c <= 'Z') ? (char)(c + 32) : c;
    if (c >= '\u30A1' && c <= '\u30F6')
      return (char)(c - 0x60);
    int i = ACCENTS.indexOf(c);
    return i >= 0 ? PLAIN.charAt(i) : c;
  }

  static String normalize(String s)
  {
    char[] c = s.toCharArray();
    for (int i = 0; i < c.length; i++) c[i] = normalize(c[i]);
    return new String(c);
  }

  public int count() { return _count; }
  public List<Section> sections() { return _sections; }

  public String sign(int line)
  {
    return _raw.substring(_starts[line], _raw.indexOf('\t', _starts[line]));
  }

  /** Readings and description. */
  public String describe(int line)
  {
    int a = _raw.indexOf('\t', _starts[line]) + 1;
    int b = _raw.indexOf('\t', a);
    int e = _raw.indexOf('\n', b);
    if (e < 0) e = _raw.length();
    String r = _raw.substring(a, b), d = _raw.substring(b + 1, e);
    return r.equals("") ? d : d.equals("") ? r : r + "  ·  " + d;
  }

  /** Line of a sign, -1 if it's not found. */
  public int find(String sign)
  {
    for (int i = -1; (i = _raw.indexOf(sign + "\t", i + 1)) >= 0;)
      if (i == 0 || _raw.charAt(i - 1) == '\n')
        return line_at(i);
    return -1;
  }

  int line_at(int offset)
  {
    int i = java.util.Arrays.binarySearch(_starts, 0, _count, offset);
    return i >= 0 ? i : -i - 2;
  }

  /** A result and how well it matches. */
  public static final class Match
  {
    public final SignIndex index;
    public final int line;
    public final int score;
    Match(SignIndex i, int l, int s) { index = i; line = l; score = s; }
  }

  /** Best matches first. Every word must be found. */
  public static List<Match> search(List<SignIndex> indexes, String query, int max)
  {
    List<Match> res = new ArrayList<Match>();
    String q = normalize(query).trim().replaceAll("\\s+", " ");
    if (q.equals(""))
      return res;
    String kana = q.indexOf(' ') < 0 ? romaji_to_hiragana(q) : null;
    for (SignIndex x : indexes)
      x.search(q, kana, res);
    Collections.sort(res, new Comparator<Match>() {
      public int compare(Match a, Match b) { return b.score - a.score; }
    });
    return res.size() > max ? new ArrayList<Match>(res.subList(0, max)) : res;
  }

  void search(String q, String kana, List<Match> res)
  {
    Map<Integer, Integer> best = new HashMap<Integer, Integer>();
    String[] words = q.split(" ");
    for (String needle : new String[]{ words[0], kana })
    {
      if (needle == null)
        continue;
      for (int i = -1; (i = _norm.indexOf(needle, i + 1)) >= 0;)
      {
        int l = line_at(i);
        if (l < 0)
          continue;
        int s = score(l, i, needle, q, words, needle == kana);
        Integer prev = best.get(l);
        if (s > 0 && (prev == null || prev < s))
          best.put(l, s);
      }
    }
    for (Map.Entry<Integer, Integer> e : best.entrySet())
      res.add(new Match(this, e.getKey(), e.getValue()
            - (e.getKey() >= _rare ? 150 : 0)));
  }

  /** Score of the match of [needle] at offset [i], 0 if it's not a match. */
  int score(int l, int i, String needle, String q, String[] words, boolean is_kana)
  {
    int start = _starts[l];
    int a = _norm.indexOf('\t', start), b = _norm.indexOf('\t', a + 1);
    int e = _norm.indexOf('\n', b);
    if (e < 0) e = _norm.length();
    if (i >= e) // In the title of a section
      return 0;
    if (i < a) // The sign itself
      return q.equals(_norm.substring(start, a)) ? 2000 : 0;
    boolean word_start = !is_word(_norm.charAt(i - 1));
    int end = i + needle.length();
    boolean word_end = end >= e || !is_word(_norm.charAt(end));
    if (i < b)
    {
      if (words.length > 1 || !word_start || !word_end)
        return 0;
      // The first readings are the most common
      return (is_kana ? 640 : 650) - Math.min(40, (i - a) * 2);
    }
    if (is_kana || !word_start)
      return 0;
    // A meaning of its own: ", water," or ", to eat;"
    int qe = i + q.length();
    int gs = i;
    if (_norm.startsWith("to ", i - 3)) gs = i - 3;
    if (_norm.startsWith(q, i) && (qe >= e || ",;".indexOf(_norm.charAt(qe)) >= 0)
        && (gs == b + 1 || (gs >= 2 && ",;".indexOf(_norm.charAt(gs - 2)) >= 0)))
      return 700 - Math.min(60, i - b);
    int s = word_end ? 500 : 300;
    for (int w = 1; w < words.length; w++)
    {
      int p = find_word(words[w], a, e);
      if (p == 0)
        return 0;
      if (p == 1)
        s = Math.min(s, 300);
    }
    return s - Math.min(200, e - b); // Shorter descriptions first
  }

  /** 2 if the word is between [a] and [e], 1 if a word starts with it. */
  int find_word(String w, int a, int e)
  {
    int r = 0;
    for (int i = a; (i = _norm.indexOf(w, i + 1)) >= 0 && i < e;)
      if (!is_word(_norm.charAt(i - 1)))
      {
        int end = i + w.length();
        if (end >= e || !is_word(_norm.charAt(end)))
          return 2;
        r = 1;
      }
    return r;
  }

  static boolean is_word(char c) { return Character.isLetterOrDigit(c) || c == 'ー'; }

  static final String[] KANA = (
      "kya きゃ kyu きゅ kyo きょ sha しゃ shu しゅ sho しょ cha ちゃ chu ちゅ cho ちょ "
      + "nya にゃ nyu にゅ nyo にょ hya ひゃ hyu ひゅ hyo ひょ mya みゃ myu みゅ myo みょ "
      + "rya りゃ ryu りゅ ryo りょ gya ぎゃ gyu ぎゅ gyo ぎょ bya びゃ byu びゅ byo びょ "
      + "pya ぴゃ pyu ぴゅ pyo ぴょ shi し chi ち tsu つ ja じゃ ju じゅ jo じょ ji じ fu ふ "
      + "ka か ki き ku く ke け ko こ sa さ su す se せ so そ ta た te て to と "
      + "na な ni に nu ぬ ne ね no の ha は hi ひ he へ ho ほ ma ま mi み mu む me め mo も "
      + "ya や yu ゆ yo よ ra ら ri り ru る re れ ro ろ wa わ wo を ga が gi ぎ gu ぐ ge げ go ご "
      + "za ざ zu ず ze ぜ zo ぞ da だ de で do ど ba ば bi び bu ぶ be べ bo ぼ "
      + "pa ぱ pi ぴ pu ぷ pe ぺ po ぽ a あ i い u う e え o お n ん").split(" ");

  /** [null] if it's not Japanese written in Latin letters. */
  static String romaji_to_hiragana(String s)
  {
    StringBuilder b = new StringBuilder();
    int i = 0;
    next: while (i < s.length())
    {
      // Doubled consonant, as in "gakkou"
      if (i + 1 < s.length() && s.charAt(i) == s.charAt(i + 1)
          && "kstpgzdbc".indexOf(s.charAt(i)) >= 0)
      {
        b.append('っ');
        i++;
        continue;
      }
      for (int k = 0; k < KANA.length; k += 2)
        if (s.startsWith(KANA[k], i))
        {
          b.append(KANA[k + 1]);
          i += KANA[k].length();
          continue next;
        }
      return null;
    }
    return b.length() == 0 ? null : b.toString();
  }
}

package juloo.keyboard2.editor;

import java.util.Arrays;

/** Where each line of a text starts. */
public final class LineIndex
{
  int[] _starts = new int[]{ 0 };
  int _count = 1;

  public void update(CharSequence s)
  {
    _count = 1;
    int len = s.length();
    char[] buf = new char[Math.min(len, 4096)];
    for (int i = 0; i < len; i += buf.length)
    {
      int end = Math.min(len, i + buf.length);
      android.text.TextUtils.getChars(s, i, end, buf, 0);
      for (int j = 0; j < end - i; j++)
        if (buf[j] == '\n')
          add(i + j + 1);
    }
  }

  void add(int start)
  {
    if (_count == _starts.length)
      _starts = Arrays.copyOf(_starts, _count * 2);
    _starts[_count++] = start;
  }

  /** Number of lines. */
  public int count() { return _count; }

  /** Line containing the character at [offset], from 0. */
  public int line_at(int offset)
  {
    int i = Arrays.binarySearch(_starts, 0, _count, offset);
    return i >= 0 ? i : -i - 2;
  }

  public int start(int line) { return _starts[line]; }
}

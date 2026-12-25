package juloo.keyboard2.editor;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Notes and options of the text editor. Notes are files private to the app,
    saved as they are typed. */
final class EditorStore
{
  static final Charset UTF8 = Charset.forName("UTF-8");
  /** Larger files would make typing slow. */
  static final int MAX_BYTES = 2000000;

  final SharedPreferences prefs;
  final File _dir;

  EditorStore(Context ctx)
  {
    prefs = ctx.getSharedPreferences("editor", Context.MODE_PRIVATE);
    _dir = new File(ctx.getFilesDir(), "notes");
    _dir.mkdirs();
  }

  File file(String id) { return new File(_dir, id + ".txt"); }

  String create()
  {
    long t = System.currentTimeMillis();
    while (file(Long.toString(t)).exists())
      t++;
    return Long.toString(t);
  }

  /** Notes, last modified first. */
  List<String> list()
  {
    File[] files = _dir.listFiles();
    List<String> ids = new ArrayList<String>();
    if (files == null)
      return ids;
    final java.util.Map<File, Long> times = new java.util.HashMap<File, Long>();
    for (File f : files)
      times.put(f, f.lastModified());
    List<File> l = new ArrayList<File>(Arrays.asList(files));
    Collections.sort(l, new Comparator<File>() {
      public int compare(File a, File b)
      {
        int c = times.get(b).compareTo(times.get(a));
        return c != 0 ? c : b.getName().compareTo(a.getName());
      }
    });
    for (File f : l)
      if (f.getName().endsWith(".txt"))
        ids.add(f.getName().substring(0, f.getName().length() - 4));
    return ids;
  }

  String read(String id)
  {
    if (!file(id).exists())
      return "";
    try
    {
      InputStream in = new FileInputStream(file(id));
      try { return new String(read_all(in, Integer.MAX_VALUE), UTF8); }
      finally { in.close(); }
    }
    catch (IOException _e) { return null; }
  }

  /** The previous version is kept until the new one is entirely written.
      Returns whether it was saved. */
  boolean write(String id, String text)
  {
    File tmp = new File(_dir, id + ".tmp");
    try
    {
      FileOutputStream out = new FileOutputStream(tmp);
      try
      {
        out.write(text.getBytes(UTF8));
        out.getFD().sync();
      }
      finally { out.close(); }
      return tmp.renameTo(file(id));
    }
    catch (IOException _e) { return false; }
  }

  void delete(String id)
  {
    file(id).delete();
    prefs.edit().remove("uri_" + id).remove("name_" + id)
      .remove("crlf_" + id).remove("dirty_" + id).remove("sel_" + id)
      .remove("font_" + id).remove("fonts_" + id).apply();
  }

  /** First line that isn't empty, [null] if there's none. */
  static String title(CharSequence text)
  {
    int len = text.length(), i = 0;
    while (i < len && Character.isWhitespace(text.charAt(i)))
      i++;
    int end = i;
    while (end < len && end - i < 60 && text.charAt(end) != '\n')
      end++;
    return i == end ? null : text.subSequence(i, end).toString().trim();
  }

  static byte[] read_all(InputStream in, int max) throws IOException
  {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[16384];
    int n;
    while ((n = in.read(buf)) > 0)
    {
      out.write(buf, 0, n);
      if (out.size() > max)
        return null;
    }
    return out.toByteArray();
  }

  /** Text of a file or [null] if it's not a text file, to avoid damaging it
      when saving. */
  static String decode(byte[] b)
  {
    try
    {
      String s = UTF8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(b)).toString();
      return s.indexOf('\0') >= 0 ? null : s;
    }
    catch (java.nio.charset.CharacterCodingException _e) { return null; }
  }

  /** Whether every line ends in the Windows way. */
  static boolean is_crlf(String s)
  {
    int crlf = 0, n = 0;
    for (int i = 0; i < s.length(); i++)
    {
      if (s.charAt(i) != '\n') continue;
      n++;
      if (i > 0 && s.charAt(i - 1) == '\r') crlf++;
    }
    return n > 0 && n == crlf;
  }
}

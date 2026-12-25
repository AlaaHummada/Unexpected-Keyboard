package juloo.keyboard2.art;

import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build.VERSION;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Fonts bundled with the app and fonts added by the user, for example for
    scripts that are not in Unicode. */
public final class Fonts
{
  public static final class Font
  {
    public final String id;
    public final String name;
    public final boolean imported;
    /** Text that shows the font next to its name, [null] if the name can be
        written in the font. */
    public final String sample;
    Font(String i, String n, boolean imp, String s) { id = i; name = n; imported = imp; sample = s; }
  }

  /** {file in [assets/fonts], name} */
  static final String[][] BUNDLED = new String[][]{
    {"ArefRuqaa-Regular.ttf", "رقعة Ruqaa"},
    {"NotoNastaliqUrdu.ttf", "نستعليق Nastaliq"},
    {"ReemKufi.ttf", "كوفي Kufi"},
    {"Qahiri-Regular.ttf", "قاهري Old Kufi"},
    {"Amiri-Regular.ttf", "نسخ Naskh"},
    {"Katibeh-Regular.ttf", "كاتبة Katibeh"},
    {"Rakkas-Regular.ttf", "رقّاص Poster"},
    {"Blaka-Regular.ttf", "بلاكا Blackletter"},
    {"UnifrakturMaguntia-Book.ttf", "Fraktur"},
    // Invented scripts, drawn from text in Latin letters
    {"Tengwar.ttf", "Tengwar (Elvish)", "elen"},
    {"Cirth.ttf", "Cirth (Dwarvish)", "moria"},
    {"AurebeshAF-Canon.otf", "Aurebesh (Star Wars)", "jedi"},
    {"MandoAF-Classic.otf", "Mandalorian (Star Wars)", "beskar"},
    {"Klingon.ttf", "Klingon", "tlhIngan"},
    {"StandardGalactic.ttf", "Galactic (enchanting table)", "magic"},
    {"Dni.ttf", "D'ni (Myst)", "shorah"},
    {"Gargoyle.ttf", "Gargish (Ultima)", "agra"},
    {"Voynich.ttf", "Voynich", "daiin"},
  };

  static final int MAX_BYTES = 20000000;
  static final Map<String, Typeface> _cache = new HashMap<String, Typeface>();

  static File dir(Context ctx) { return new File(ctx.getFilesDir(), "fonts"); }

  /** The user's fonts first. */
  public static List<Font> list(Context ctx)
  {
    List<Font> l = new ArrayList<Font>();
    File[] files = null;
    try { files = dir(ctx).listFiles(); } catch (Exception _e) {}
    if (files != null)
    {
      Arrays.sort(files);
      for (File f : files)
        if (!f.getName().endsWith(".tmp"))
          l.add(new Font("file:" + f.getName(), display_name(f.getName()), true, "dovah"));
    }
    for (String[] b : BUNDLED)
      l.add(new Font(b[0], b[1], false, b.length > 2 ? b[2] : null));
    return l;
  }

  static String display_name(String file)
  {
    int dot = file.lastIndexOf('.');
    String n = (dot > 0) ? file.substring(0, dot) : file;
    return n.replace('_', ' ').trim();
  }

  /** [null] if the font doesn't exist or can't be read. */
  public static Typeface get(Context ctx, String id)
  {
    if (id == null || id.equals(""))
      return null;
    if (_cache.containsKey(id))
      return _cache.get(id);
    Typeface t = null;
    try
    {
      if (id.startsWith("file:"))
        t = read(new File(dir(ctx), id.substring(5)));
      else
        t = Typeface.createFromAsset(ctx.getAssets(), "fonts/" + id);
    }
    catch (RuntimeException _e) {}
    _cache.put(id, t);
    return t;
  }

  static Typeface read(File f)
  {
    if (!f.exists() || !is_font(f))
      return null;
    if (VERSION.SDK_INT >= 26)
      return new Typeface.Builder(f).build(); // [null] if it's not a font
    return Typeface.createFromFile(f);
  }

  /** Add a font from a file or a zip archive. Returns its id or [null] if it's not a font. */
  public static String add(Context ctx, Uri uri, String name)
  {
    name = clean_name(name);
    File d = dir(ctx);
    d.mkdirs();
    File tmp = new File(d, "import.tmp");
    try
    {
      InputStream in = new java.io.BufferedInputStream(
          ctx.getContentResolver().openInputStream(uri));
      try
      {
        in.mark(8);
        boolean zip = in.read() == 'P' && in.read() == 'K';
        in.reset();
        if (zip)
        {
          name = find_in_zip(in = new ZipInputStream(in));
          if (name == null)
            return null;
        }
        if (!copy(in, tmp))
          return null;
      }
      finally { in.close(); }
      if (read(tmp) == null || !tmp.renameTo(new File(d, name)))
        return null;
      _cache.remove("file:" + name);
      return "file:" + name;
    }
    catch (Exception _e) { return null; }
    finally { tmp.delete(); }
  }

  /** Fonts are often shared as zip archives. Move to the first font and return
      its name, [null] if there's none. */
  static String find_in_zip(InputStream in) throws IOException
  {
    ZipEntry e;
    while ((e = ((ZipInputStream)in).getNextEntry()) != null)
    {
      String n = e.getName().substring(e.getName().lastIndexOf('/') + 1);
      String l = n.toLowerCase();
      // Archives made by macOS have useless files starting with "._"
      if (!e.isDirectory() && (l.endsWith(".ttf") || l.endsWith(".otf"))
          && !n.startsWith("."))
        return clean_name(n);
    }
    return null;
  }

  static String clean_name(String name)
  {
    name = name.replaceAll("[/\\\\:\\p{Cntrl}]", " ").trim()
      .replaceAll("^[. ]+", ""); // Not a hidden file
    return name.equals("") ? "font.ttf" : name;
  }

  static boolean copy(InputStream in, File to) throws IOException
  {
    FileOutputStream out = new FileOutputStream(to);
    try
    {
      byte[] buf = new byte[65536];
      int n, total = 0;
      while ((n = in.read(buf)) > 0)
      {
        out.write(buf, 0, n);
        if ((total += n) > MAX_BYTES)
          return false;
      }
      return total > 0;
    }
    finally { out.close(); }
  }

  /** TrueType, OpenType or collection. */
  static boolean is_font(File f)
  {
    byte[] b = new byte[4];
    try
    {
      InputStream in = new FileInputStream(f);
      try { if (in.read(b) < 4) return false; }
      finally { in.close(); }
    }
    catch (IOException _e) { return false; }
    int m = ((b[0] & 0xFF) << 24) | ((b[1] & 0xFF) << 16) | ((b[2] & 0xFF) << 8) | (b[3] & 0xFF);
    return m == 0x00010000 || m == 0x4F54544F || m == 0x74746366 || m == 0x74727565;
  }

  public static void delete(Context ctx, String id)
  {
    if (id.startsWith("file:"))
      new File(dir(ctx), id.substring(5)).delete();
    _cache.remove(id);
  }
}

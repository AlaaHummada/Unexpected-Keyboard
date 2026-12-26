package juloo.keyboard2.art;

/** Tells the keyboard which font is being written in the text editor, so that
    the keys show the letters in the same font. */
public final class KeysFont
{
  /** [EditorInfo.privateImeOptions] of the text editor. */
  public static final String IME_OPTION = "juloo.keyboard2.keys_font";

  /** See [Fonts], empty for the default font. */
  static String _id = "";
  static Runnable _listener = null;

  public static String get() { return _id; }

  public static void set(String id)
  {
    if (id.equals(_id))
      return;
    _id = id;
    if (_listener != null)
      _listener.run();
  }

  /** Called when the font changes. */
  public static void listen(Runnable r) { _listener = r; }

  /** Does nothing if an other listener was set since. */
  public static void unlisten(Runnable r)
  {
    if (_listener == r)
      _listener = null;
  }
}

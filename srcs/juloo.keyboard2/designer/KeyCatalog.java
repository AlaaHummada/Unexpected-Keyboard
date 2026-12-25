package juloo.keyboard2.designer;

import java.util.ArrayList;
import java.util.List;

/** The special keys offered by the key picker. */
final class KeyCatalog
{
  static final class Entry
  {
    /** Name of the key in layout descriptions, [null] for a section title. */
    final String key;
    final String descr;
    Entry(String k, String d) { key = k; descr = d; }
  }

  /** {key, description}, or {title} to start a section. */
  static final String[][] KEYS = new String[][]{
    {"Basics"},
    {"space", "Space"},
    {"backspace", "Backspace"},
    {"enter", "Enter / new line"},
    {"shift", "Shift"},
    {"capslock", "Caps Lock"},
    {"delete", "Forward delete"},
    {"tab", "Tab"},
    {"esc", "Escape"},
    {"action", "The app's button: Search, Send, Done…"},
    {"removed", "Keep this spot empty (the app won't add extra keys here)"},
    {"Move around"},
    {"left", "Left arrow"},
    {"right", "Right arrow"},
    {"up", "Up arrow"},
    {"down", "Down arrow"},
    {"home", "Start of line (Home)"},
    {"end", "End of line (End)"},
    {"page_up", "Page up"},
    {"page_down", "Page down"},
    {"cursor_left", "Slide the cursor left"},
    {"cursor_right", "Slide the cursor right"},
    {"jump_forward", "Jump forward to a character"},
    {"jump_backward", "Jump back to a character"},
    {"Edit text"},
    {"copy", "Copy"},
    {"cut", "Cut"},
    {"paste", "Paste"},
    {"pasteAsPlainText", "Paste as plain text"},
    {"selectAll", "Select all"},
    {"undo", "Undo"},
    {"redo", "Redo"},
    {"find", "Find in text"},
    {"delete_word", "Delete word before the cursor"},
    {"forward_delete_word", "Delete word after the cursor"},
    {"delete_in_word", "Delete the whole word"},
    {"select_in_word", "Select the whole word"},
    {"delete_inside", "Delete inside brackets or quotes"},
    {"delete_around", "Delete brackets or quotes and their content"},
    {"select_inside", "Select inside brackets or quotes"},
    {"shareText", "Share the selected text"},
    {"Keyboard"},
    {"switch_numeric", "Numbers and symbols"},
    {"switch_emoji", "Emojis"},
    {"switch_clipboard", "Clipboard"},
    {"switch_greekmath", "Greek and math"},
    {"switch_forward", "Next layout"},
    {"switch_backward", "Previous layout"},
    {"sign_picker", "Signs: cuneiform, hieroglyphs, kanji, symbols"},
    {"picture_text", "Calligraphy: write in any font, send as a picture"},
    {"text_editor", "Text editor, notes"},
    {"toggle_floating", "Floating keyboard on or off"},
    {"config", "Keyboard settings"},
    {"change_method", "Switch to another keyboard app"},
    {"voice_typing", "Voice typing"},
    {"hide_self", "Hide the keyboard"},
    {"Modifiers"},
    {"ctrl", "Ctrl"},
    {"alt", "Alt"},
    {"fn", "Fn"},
    {"meta", "Meta / Windows key"},
    {"compose", "Compose: combine the next keys"},
    {"superscript", "Superscript: next key raised ²"},
    {"subscript", "Subscript: next key lowered ₂"},
    {"Accents for the next letter"},
    {"accent_aigu", "Acute é"},
    {"accent_grave", "Grave è"},
    {"accent_circonflexe", "Circumflex ê"},
    {"accent_trema", "Umlaut / diaeresis ü"},
    {"accent_tilde", "Tilde ñ"},
    {"accent_cedille", "Cedilla ç ş"},
    {"accent_breve", "Breve ğ"},
    {"accent_caron", "Caron š"},
    {"accent_ring", "Ring å"},
    {"accent_macron", "Macron ā"},
    {"accent_ogonek", "Ogonek ą"},
    {"accent_dot_above", "Dot above ż İ"},
    {"accent_dot_below", "Dot below ạ"},
    {"accent_double_aigu", "Double acute ő"},
    {"accent_slash", "Slash ø"},
    {"accent_horn", "Horn ơ"},
    {"accent_hook_above", "Hook above ả"},
    {"Arabic harakat"},
    {"\u064E", "Fatha"},
    {"\u064F", "Damma"},
    {"\u0650", "Kasra"},
    {"\u0652", "Sukun"},
    {"\u0651", "Shadda"},
    {"\u064B", "Fathatan"},
    {"\u064C", "Dammatan"},
    {"\u064D", "Kasratan"},
    {"\u0670", "Dagger alef"},
    {"\u0653", "Maddah"},
    {"\u0640", "Tatweel"},
    {"Invisible characters"},
    {"nbsp", "Non-breaking space"},
    {"zwnj", "Zero-width non-joiner (half space)"},
    {"zwj", "Zero-width joiner"},
    {"lrm", "Left-to-right mark"},
    {"rlm", "Right-to-left mark"},
    {"Function keys"},
    {"f1", "F1"}, {"f2", "F2"}, {"f3", "F3"}, {"f4", "F4"},
    {"f5", "F5"}, {"f6", "F6"}, {"f7", "F7"}, {"f8", "F8"},
    {"f9", "F9"}, {"f10", "F10"}, {"f11", "F11"}, {"f12", "F12"},
    {"insert", "Insert"},
    {"menu", "Menu"},
    {"scroll_lock", "Scroll lock"},
  };

  /** Entries matching every word of [query], with the titles of the sections
      that aren't empty. */
  static List<Entry> search(String query)
  {
    String[] words = query.toLowerCase().trim().split("\\s+");
    List<Entry> res = new ArrayList<Entry>();
    Entry title = null;
    for (String[] k : KEYS)
    {
      if (k.length == 1)
      {
        title = new Entry(null, k[0]);
        continue;
      }
      String hay = (k[0] + " " + k[1] + " " + title_text(title)).toLowerCase();
      boolean ok = true;
      for (String w : words)
        if (!hay.contains(w)) { ok = false; break; }
      if (!ok)
        continue;
      if (res.isEmpty() || !section_open(res, title))
        res.add(title);
      res.add(new Entry(k[0], k[1]));
    }
    return res;
  }

  private static boolean section_open(List<Entry> l, Entry title)
  {
    return l.contains(title);
  }

  private static String title_text(Entry t) { return (t == null) ? "" : t.descr; }

  /** Description of a key, [null] if it isn't in the catalog. */
  static String describe(String key)
  {
    for (String[] k : KEYS)
      if (k.length == 2 && k[0].equals(key))
        return k[1];
    return null;
  }
}

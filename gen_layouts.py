#!/usr/bin/env python

# Generates the list of layouts in res/values/layouts.xml from the layout files
# in srcs/layouts. Every layouts must have a 'name' attribute to be listed.

import itertools as it
import sys, os, glob
import xml.etree.ElementTree as XML

# Sections of the list, in order. A layout goes into the first section that has
# its id or a prefix of it (ending with '_'). Layouts are listed in the same
# order as here, then by name.
GROUPS = [
    ("compact", [ "latn_qwerty_en_tr", "arab_extended",
                 "arab_extended_full", "arab_minimal", "arab_decorative",
                 "latn_minimal", "latn_qwerty_minimal",
                 "jpan_hiragana_minimal" ]),
    ("english", [ "latn_qwerty_us", "latn_qwerty_gb", "latn_colemak",
                 "latn_dvorak", "latn_workman_us", "latn_neo2", "latn_bone",
                 "latn_qwerty_apl", "latn_qwerty_bqn" ]),
    ("style", [ "style_" ]),
    ("ancient", [ "phnx_", "armi_", "syrc_", "hebr_biblical",
                 "sarb_", "egyp_", "xsux_", "ugar_", "xpeo_",
                 "orkh_", "runr_", "goth_", "ital_", "ogam_" ]),
    ("arabic", [ "arab_", "urdu_" ]),
    ("latin", [ "latn_", "latin_" ]),
    ("cyrillic", [ "cyrl_", "grek_" ]),
    ("indic", [ "beng_", "deva_", "guj_", "kann_", "sinhala_", "tamil_" ]),
    ("other", [ "" ]),
]

# Read a layout from a file. Returns [None] if [fname] is not a layout.
def read_layout(fname):
    root = XML.parse(fname).getroot()
    if root.tag != "keyboard":
        return None
    return { "name": root.get("name") }

# Yields the id (based on the file name) and the display name for every layouts
def read_layouts(files):
    for layout_file in files:
        layout_id, _ = os.path.splitext(os.path.basename(layout_file))
        layout = read_layout(layout_file)
        if layout == None:
            print("Not a layout file: %s" % layout_file)
        elif layout["name"] == None:
            print("Layout doesn't have a name: %s" % layout_id)
        else:
            yield (layout_id, layout["name"])

# Position of a layout in the list: index of its group, index in the group.
def position(layout_id):
    for g, (_, ids) in enumerate(GROUPS):
        for i, prefix in enumerate(ids):
            if layout_id == prefix or (prefix.endswith("_") or prefix == "") \
                    and layout_id.startswith(prefix):
                return g, i
    raise Exception("No group for layout %s" % layout_id)

# Returns a list. 'layouts' can be an iterator.
def sort_layouts(layouts):
    return sorted(layouts, key=lambda l: (position(l[0]), l[1], l[0]))

def group_name(layout_id):
    if layout_id in ["system", "custom"]:
        return ""
    return "@string/layout_group_" + GROUPS[position(layout_id)[0]][0]

# Write the XML arrays used in the preferences.
def generate_arrays(out, layouts):
    def mk_array(tag, name, strings_items):
        elem = XML.Element(tag, name=name)
        for s in strings_items:
            item = XML.Element("item")
            item.text = s
            elem.append(item)
        return elem
    system_item = [ ("system", "@string/pref_layout_e_system") ]
    custom_item = [ ("custom", "@string/pref_layout_e_custom") ]
    values_items, entries_items = zip(*(system_item + layouts + custom_item)) # unzip
    ids_items = map(lambda s: "@xml/%s" % s if s not in ["system", "custom"] else "-1", values_items)
    root = XML.Element("resources")
    root.append(XML.Comment(text=" DO NOT EDIT. This file is generated, run 'gradle genLayoutsList'. "))
    root.append(mk_array("string-array", "pref_layout_values", values_items))
    root.append(mk_array("string-array", "pref_layout_entries", entries_items))
    root.append(mk_array("string-array", "pref_layout_groups", map(group_name, values_items)))
    root.append(mk_array("integer-array", "layout_ids", ids_items))
    XML.indent(root)
    XML.ElementTree(element=root).write(out, encoding="utf-8", xml_declaration=True)

layouts = sort_layouts(read_layouts(glob.glob("srcs/layouts/*.xml")))
with open("res/values/layouts.xml", "wb") as out:
    generate_arrays(out, layouts)
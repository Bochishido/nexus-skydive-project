#!/usr/bin/env python3
"""Small JSON-in/JSON-out helper for the Node X11 adapter and integration tests."""
import json
import os
import sys

from Xlib import X, XK, display
from Xlib.ext import xtest

KEYSYMS = {
    "ENTER": "Return", "TAB": "Tab", "ESC": "Escape", "ESCAPE": "Escape",
    "BACKSPACE": "BackSpace", "DELETE": "Delete", "SPACE": "space",
    "ARROWUP": "Up", "ARROWDOWN": "Down", "ARROWLEFT": "Left", "ARROWRIGHT": "Right",
    "HOME": "Home", "END": "End", "PAGEUP": "Prior", "PAGEDOWN": "Next",
}
MODIFIERS = {"CTRL": "Control_L", "ALT": "Alt_L", "SHIFT": "Shift_L", "META": "Super_L"}


def text_property(window, atom_name):
    atom = window.get_full_property(dpy.intern_atom(atom_name), X.AnyPropertyType)
    if atom is None or atom.value is None:
        return ""
    value = atom.value
    if isinstance(value, bytes):
        return value.decode("utf-8", "replace")
    if hasattr(value, "tobytes"):
        return value.tobytes().decode("utf-8", "replace")
    return str(value)


def wm_class(window):
    try:
        value = window.get_wm_class()
        if not value:
            return ("", "")
        return (str(value[0] or ""), str(value[1] or value[0] or ""))
    except Exception:
        return ("", "")


def visible_windows():
    root = dpy.screen().root
    out = []
    seen = set()
    def visit(window, depth=0):
        if depth > 8 or window.id in seen:
            return
        seen.add(window.id)
        try:
            attrs = window.get_attributes()
            if attrs.map_state != X.IsViewable or attrs.override_redirect:
                return
            instance, klass = wm_class(window)
            if klass:
                geometry = window.get_geometry()
                translated = window.translate_coords(root, 0, 0)
                title = text_property(window, "_NET_WM_NAME") or window.get_wm_name() or ""
                title = str(title).replace("\x00", " ").strip()[:240]
                out.append({
                    "xid": int(window.id), "instance": instance[:128], "class": klass[:128],
                    "title": title, "x": int(translated.x), "y": int(translated.y),
                    "width": int(geometry.width), "height": int(geometry.height),
                })
                return
            for child in window.query_tree().children:
                visit(child, depth + 1)
        except Exception:
            return
    for child in root.query_tree().children:
        visit(child)
    return out


def active_window():
    root = dpy.screen().root
    prop = root.get_full_property(dpy.intern_atom("_NET_ACTIVE_WINDOW"), X.AnyPropertyType)
    if prop is not None and len(prop.value):
        xid = int(prop.value[0])
        try:
            return dpy.create_resource_object("window", xid)
        except Exception:
            pass
    focus = dpy.get_input_focus().focus
    try:
        if isinstance(focus, int) or focus == X.NONE:
            return None
        # Resolve a child widget back to its top-level WM_CLASS window.
        root_id = dpy.screen().root.id
        current = focus
        seen = set()
        # X11 window trees can change while another process reparents or
        # destroys a focused child. Bound traversal and reject parent cycles
        # rather than allowing a helper process to spin indefinitely.
        for _ in range(32):
            if current is None or current.id == root_id or current.id in seen:
                return None
            seen.add(current.id)
            if wm_class(current)[1]:
                return current
            current = current.query_tree().parent
        return None
    except Exception:
        return None


def verify_window(xid, expected_class):
    window = dpy.create_resource_object("window", xid)
    attrs = window.get_attributes()
    if attrs.map_state != X.IsViewable:
        raise ValueError("X11_WINDOW_NOT_VISIBLE")
    if wm_class(window)[1] != expected_class:
        raise ValueError("X11_WINDOW_IDENTITY_CHANGED")
    geometry = window.get_geometry()
    translated = window.translate_coords(dpy.screen().root, 0, 0)
    if geometry.width <= 0 or geometry.height <= 0:
        raise ValueError("X11_WINDOW_GEOMETRY_INVALID")
    return window, {
        "x": int(translated.x), "y": int(translated.y),
        "width": int(geometry.width), "height": int(geometry.height),
    }


def keycode(key_name):
    symbol = KEYSYMS.get(key_name)
    if not symbol:
        raise ValueError("X11_KEY_NOT_ALLOWED")
    code = dpy.keysym_to_keycode(getattr(XK, "XK_" + symbol))
    if not code:
        raise ValueError("X11_KEY_UNAVAILABLE")
    return code


def dispatch_key(key, modifiers):
    active = active_window()
    if active is None:
        raise ValueError("X11_NO_ACTIVE_WINDOW")
    active_class = wm_class(active)[1]
    if active_class not in ALLOWLIST:
        raise ValueError("X11_ACTIVE_WINDOW_OUT_OF_SCOPE")
    pressed = []
    try:
        for modifier in modifiers:
            mod_code = keycode(MODIFIERS[modifier])
            xtest.fake_input(dpy, X.KeyPress, detail=mod_code)
            pressed.append(mod_code)
        code = keycode(key)
        xtest.fake_input(dpy, X.KeyPress, detail=code)
        xtest.fake_input(dpy, X.KeyRelease, detail=code)
    finally:
        for mod_code in reversed(pressed):
            xtest.fake_input(dpy, X.KeyRelease, detail=mod_code)
        dpy.sync()
    return {"dispatched": True, "activeClass": active_class}


def main(request):
    operation = request.get("op")
    if operation == "inspect":
        windows = visible_windows()
        active = active_window()
        active_class = wm_class(active)[1] if active is not None else ""
        screen = dpy.screen()
        return {"windows": windows, "activeClass": active_class,
                "width": int(screen.width_in_pixels), "height": int(screen.height_in_pixels)}
    if operation == "click":
        window, geometry = verify_window(int(request["xid"]), request["class"])
        root = dpy.screen().root
        x = geometry["x"] + geometry["width"] // 2
        y = geometry["y"] + geometry["height"] // 2
        window.set_input_focus(X.RevertToParent, X.CurrentTime)
        xtest.fake_input(dpy, X.MotionNotify, root=root, x=x, y=y)
        xtest.fake_input(dpy, X.ButtonPress, detail=1)
        xtest.fake_input(dpy, X.ButtonRelease, detail=1)
        dpy.sync()
        return {"dispatched": True, "x": x, "y": y, "class": request["class"]}
    if operation == "keypress":
        return dispatch_key(request["key"], request.get("modifiers", []))
    if operation == "back":
        return dispatch_key("ARROWLEFT", ["ALT"])
    if operation == "scroll":
        active = active_window()
        if active is None or wm_class(active)[1] not in ALLOWLIST:
            raise ValueError("X11_ACTIVE_WINDOW_OUT_OF_SCOPE")
        direction = request["direction"]
        button = {"up": 4, "down": 5, "left": 6, "right": 7}[direction]
        repeats = max(1, min(10, int(request["delta"]) // 120 or 1))
        for _ in range(repeats):
            xtest.fake_input(dpy, X.ButtonPress, detail=button)
            xtest.fake_input(dpy, X.ButtonRelease, detail=button)
        dpy.sync()
        return {"dispatched": True, "activeClass": wm_class(active)[1], "repeats": repeats}
    raise ValueError("X11_OPERATION_NOT_SUPPORTED")


if __name__ == "__main__":
    request = json.loads(os.environ["NEXUS_X11_REQUEST"])
    ALLOWLIST = set(request.get("allowlist", []))
    dpy = display.Display(os.environ.get("DISPLAY"))
    try:
        result = main(request)
        print(json.dumps({"ok": True, "result": result}, separators=(",", ":")))
    except Exception as error:
        print(json.dumps({"ok": False, "error": str(error)[:240]}, separators=(",", ":")))
        sys.exit(2)
    finally:
        dpy.close()

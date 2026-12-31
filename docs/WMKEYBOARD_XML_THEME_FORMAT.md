
# WMKeyboard XML Theme Format

## Overview

WMKeyboard supports importing theme files written in the
WMKeyboard XML Theme Format.

This is a dedicated format. Arbitrary XML theme files from
other keyboard applications are not supported automatically.

## Root Element

The document must contain one root element:

`wmkeyboard-theme`

## Supported Attributes

| Attribute | Required | Description |
|---|---|---|
| name | Yes | Theme display name |
| dark | No | `true` or `false` |
| boardBackground | No | Keyboard board color |
| keyBackground | No | Normal key background |
| keyText | No | Key label color |
| modifierKeyBackground | No | Modifier key background |
| enterKeyBackground | No | Enter key background |
| enterKeyText | No | Enter key label color |
| accent | No | Accent color |

## Color Format

Colors must use hexadecimal notation:

- `#RRGGBB`
- `#AARRGGBB`

When alpha is omitted, it defaults to `FF`.

## Example

```xml
<?xml version="1.0" encoding="UTF-8"?>
<wmkeyboard-theme
    name="Midnight Blue"
    dark="true"
    boardBackground="#FF17181C"
    keyBackground="#FF303338"
    keyText="#FFE9E9EE"
    modifierKeyBackground="#FF222428"
    enterKeyBackground="#FF4C8DF6"
    enterKeyText="#FF0B1220"
    accent="#FF8AB4F8"
/>
```

## Import Limitations

- The XML document must be well-formed.
- The root element must be `wmkeyboard-theme`.
- The `name` attribute is required.
- Invalid color values are rejected.
- Invalid boolean values are rejected.
- The importer does not execute scripts or external resources.
- This format currently imports the supported basic colors only.

## Compatibility

The format is designed for WMKeyboard.
It does not claim compatibility with Gboard XML,
other keyboard applications, or Android binary XML files.

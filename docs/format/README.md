# AnimatorFX native format

This reference describes version 4 of the native `.afx` format. The
[JSON Schema](animation-v4.schema.json) describes the structure of its `animation.json`; it is
not the separate structured-output schema used by AnimatorFX's AI generator.
The AI fragment is generator input/output for a subset of content, not a native
document or a general interchange format: do not save it as `animation.json` or
assume its fields and defaults match this reference. Shared automation properties and values use
the native representation described here.

Examples: [animated pulse](examples/pulse.json), [nested group](examples/group.json),
[state machine](examples/state-machine.json), and an
[asset-bearing archive](../../animatorfx-samples/animations/success.afx).

## Files and validation

An `.afx` file is a ZIP archive with a UTF-8 `animation.json` at its root and asset bytes at the
paths declared in that document. Asset paths are relative to the archive root; absolute paths
and paths containing a `..` segment are rejected. The writer also rejects duplicate or unusable
asset paths and missing asset bytes. Equal documents and asset bytes produce byte-identical
archives. The reader also accepts bare JSON when no assets are referenced; bare JSON cannot
carry the asset bytes needed by an asset-bearing document.

```java
import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.model.io.AnimationIO;
import java.nio.file.Path;

AnimationFile file = AnimationIO.read(Path.of("animation.afx"));
AnimationIO.write(file, Path.of("copy.afx"));
```

The writer stores assets unchanged. `AnimationIO.write(file, path)` writes a temporary sibling
and replaces the destination after the archive has been written.
For command-line inspection, validation, rendering and approved edits, see the
[automation CLI](../../README.md#automation-cli). Its bounded entry points impose
tighter input, structure, rendering and asset limits than the core format reader.

The schema checks the current version's JSON structure, not ZIP contents. It does not validate
all numeric ranges, unique IDs, references, archive paths or asset bytes. It checks the shape
of color strings, while the reader checks the hexadecimal digits. A schema-valid document may
still be rejected by `AnimationIO.read` or `AnimationJson.fromJson`; the reader is authoritative
and reports an `AnimationFormatException` with a JSON path when available.

The reader accepts versions 1–4. Version 2 added audio, version 3 video and version 4 state
machines; those additions are optional. Older readers reject a newer `formatVersion`. The writer
always writes version 4. Missing optional members and explicit `null` both use the defaults
below; required members cannot be missing or `null`. Unknown members are ignored, and can be
lost when the document is rewritten. Missing layer, keyframe and cue IDs are generated on read;
provide stable IDs when another tool must refer to them later.

Numbers must be finite. Time is in seconds, positions and sizes in document pixels with origin
at the top left and y increasing downwards, and angles in clockwise degrees. Colors normally use
`#RRGGBB` or `#RRGGBBAA`; the writer emits uppercase eight-digit colors.

In the tables below, **A-number**, **A-vector**, **A-color**, **A-paint** and **A-path** mean
animatable values as described next. Fields not marked required are optional.

## Animated values

A static property is its value directly. An animated property is an object containing a
nonempty `keyframes` array:

```json
{"keyframes": [
  {"id": "start", "t": 0, "v": [0, 0], "e": [0.42, 0, 0.58, 1]},
  {"id": "end", "t": 1, "v": [100, 0]}
]}
```

Each keyframe requires nonnegative time `t` and a value `v` of the property's type. `id` is
optional and must be unique within that property. `e` is the easing *to the next keyframe*:
`"linear"` (default), `"hold"`, or `[x1, y1, x2, y2]` for a cubic Bezier; the x coordinates
must be in `0..1`. Keyframes are sorted by time on read. A vector is exactly `[x, y]`.

## Document

| Member | Type | Default / notes |
|---|---|---|
| `formatVersion` | integer | Required; `4` for this schema |
| `name` | string | `"Untitled"` |
| `width`, `height` | number | Required; document size |
| `frameRate` | number | `60`; used for snapping and display |
| `duration` | number | Required; seconds |
| `background` | color | Transparent |
| `layers` | layer array | Empty; ordered bottom to top |
| `markers`, `assets`, `cues`, `stateMachines` | arrays | Empty; see below |

The editor uses positive document dimensions, duration and frame rate, but the native reader does
not itself enforce positivity on these four root fields. Consumers should check their own needs.

## Layers

Every layer requires `type`: `shape`, `text`, `image`, `group`, `slot`, `audio` or `video`.
Common members:

| Member | Type | Default / notes |
|---|---|---|
| `id` | string | Generated; unique across all layers, including children |
| `name` | string | Empty |
| `exportName` | string | Empty; nonempty names are trimmed and unique across the document |
| `visible`, `locked` | boolean | `true`, `false` |
| `inPoint`, `outPoint` | number | `0`, document duration |
| `transform` | object | Identity; see below |
| `opacity` | A-number | `1` |
| `mask` | object | Absent; `layer` and `mode` required |
| `effects` | effect array | Empty |
| `motionPath` | object | Absent; `path` and A-number `progress` required, `orientToPath` defaults to `false` |

A mask's `mode` is `clip` or `alpha`; `layer` names another layer with the same parent. A layer
cannot mask itself and an audio layer cannot serve as a mask. A transform has A-vector `anchor`,
`position`, `scale`, `skew` and A-number `rotation`. Their defaults are `[0,0]`, `[0,0]`,
`[1,1]`, `[0,0]` and `0`, respectively. Scale `1` means 100%.

| Type | Additional members |
|---|---|
| `shape` | Required `geometry`; optional A-paint `fill` (default black), `stroke` and `trim`. |
| `text` | Required `text`; optional `fontFamily` (`"System"`), `fontAsset`, A-number `fontSize` (`12`), `fontWeight` (`normal` or `bold`, default `normal`), `italic` (`false`), `alignment` (`left`, `center`, `right`; default `left`), A-paint `fill` (black) and `stroke`. `fontAsset` references a font asset. |
| `image` | Required image `asset`, numeric `width` and `height`. |
| `group` | `children` array, default empty; children are ordered bottom to top. |
| `slot` | Required `slotName`, numeric `width` and `height`; optional `restTransform`, defaulting to the layer transform. Slot names are unique in the document. |
| `audio` | Required audio `asset`; optional `clipOffset` (`0`, nonnegative), A-number `volume` (`1`, values `0..1`), A-number `balance` (`0`, values `-1..1`), `loop` and `muted` (both `false`). |
| `video` | Required video `asset`, positive numeric `width` and `height`; optional `clipOffset`, A-number `volume`, `loop` and `muted` with the audio defaults and limits. |

The nesting limit is 100 layer levels, counting a top-level layer as level 1. The reader and
writer reject deeper nonempty trees.

## Geometry, paths and appearance

Geometry has a required `type`. Its other required members are:

| Type | Members |
|---|---|
| `rect` | A-vector `size`; optional A-number `cornerRadius` defaults to `0` |
| `ellipse` | A-vector `size` |
| `line` | A-vector `start`, `end` |
| `polygon` | integer `sides` (at least 3), A-number `radius` |
| `star` | integer `points` (at least 2), A-number `outerRadius`, `innerRadius` |
| `path` | A-path `path` |

A path is `{"contours":[...]}`. A contour has optional `closed` (default `false`) and `v`
(default empty). Each vertex is `[x,y]` or `[x,y,inX,inY,outX,outY]`; the in/out values are
tangent offsets relative to the point. The writer uses the six-number form.

Paint objects have a required `type`: `none`; `solid` with required `color`; `linear` with
required vector `start`, `end` and `stops`; or `radial` with required vector `center`, numeric
`radius` and `stops`. Each stop has numeric `offset` and `color`. Paint and color may be
animated where a field is marked A-paint or A-color.

A `stroke` object has A-paint `paint` (black), A-number `width` (`1`), `cap` (`butt`, `round`,
`square`; default `butt`), `join` (`miter`, `round`, `bevel`; default `miter`), numeric
`miterLimit` (`10`), numeric `dashArray` (empty), and A-number `dashOffset` (`0`). A `trim`
object has A-number `start`, `end`, `offset`, defaulting to `0`, `1`, `0`.

Each effect object has a required `type`:

- `blur`: required A-number `radius`.
- `dropShadow`: required A-number `radius`; A-color `color` (black), A-number `offsetX`,
  `offsetY`, `spread` (all `0`).
- `glow`: required A-number `level`.

## Markers, assets, cues and state machines

A marker requires `name`, numeric `start` and `end`; marker names are unique. For a state machine
to play a marker, its range must be positive, finite, and within the document duration.

An asset requires `id`, `kind` (`image`, `font`, `audio`, `video`) and archive `path`; `name`
defaults to empty. IDs are unique. A layer or cue's `asset` must refer to an asset of the
appropriate kind. The archive must contain the corresponding bytes.

A cue requires nonnegative numeric `t` and an audio `asset`; optional `id` is generated and must
be unique among cues. `name` defaults to empty, numeric `volume` to `1` (range `0..1`), and
`muted` to `false`.

A state machine requires `name` and `initialState`, with `states` and `transitions` arrays
defaulting to empty. Each state requires `name` and `marker`; `loop` defaults to `false`, and
graph coordinates `x` and `y` default to `0`. A transition requires `source` and `target`;
`event` is optional, with a missing or null event meaning completion. Names and references
within a machine must be valid; each source/event pair is unique, and a looping state cannot
have a completion transition. Machine names are unique in the document. Marker existence and
playable ranges are checked separately when a state machine is used, not by structural schema
validation alone.

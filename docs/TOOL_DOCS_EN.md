# Pixelin Tool and Subtool Guide

<p align="left">
  <strong>English</strong> ｜ 
  <a href="TOOL_DOCS_JP.md">日本語</a> ｜ 
  <a href="TOOL_DOCS_CN.md">简体中文</a>
</p>

This guide describes every selectable tool in the current editor, organized by toolbar group. Tool names and groups follow the app's `ToolId` and `ToolGroup`; UI labels may change between versions.

## Selecting Tools

Tools are organized into groups in the toolbar. Tap the currently active group button to open its options panel. If the group contains multiple tools, choose a subtool from the **Tool** picker. Available options—such as brush size, shape, snapping, and selection actions—depend on the group and selected tool.

Unless noted otherwise, drawing tools are used by pressing and dragging on the canvas. They operate on the active frame and layer. Drawing and editing operations are constrained by the current selection when one exists.

## Tool Groups

| Group | Subtools |
|---|---|
| Brush | Pen, Rainbow, Spray, Stamp, Toggle |
| Eraser | Eraser |
| Fill | Bucket, Gradient |
| Picker | Color Picker |
| Select | Marquee, Magic Wand, Color Select, Selection Brush |
| Move | Move |
| Text | Text |
| Isometric | Iso Line, Iso Vertical, Iso Horizontal, Iso Plane, Iso Cube |
| Line | Line, Arc, Curve |
| Shape | Rectangle, Ellipse, Circle, Polygon |

## Brush Group

| Subtool | Purpose and operation |
|---|---|
| **Pen** | Press and drag to draw a continuous stroke. Brush size and round/square shape are adjustable. With **Perfect Pixel** enabled, one-pixel strokes correct some diagonal corners to reduce irregular stair steps. |
| **Rainbow** | Draw a continuous stroke whose hue changes along the stroke. Brush size and shape are adjustable; **Perfect Pixel** does not change this tool's drawing behavior. |
| **Spray** | Press and drag to spray randomly distributed pixels. Brush size controls the spray radius. |
| **Stamp** | Tap or drag to stamp the current color and brush shape at each pointer position. Unlike the interpolated Pen stroke, Stamp places dabs at the pointer positions received by the app. |
| **Toggle** | Toggle pixels under the brush: pixels matching the current color become transparent; all other pixels become the current color. Brush size and shape are adjustable. |

## Eraser Group

| Subtool | Purpose and operation |
|---|---|
| **Eraser** | Drag to erase pixels, making them transparent. Brush size and round/square shape are adjustable. **Perfect Pixel** can also be used for one-pixel strokes. |

## Fill Group

| Subtool | Purpose and operation |
|---|---|
| **Bucket** | Tap a pixel to fill its connected, same-color region on the active layer with the current color. The fill uses four-way connectivity and remains constrained by the current selection. |
| **Gradient** | Drag from a start point to an end point to create a linear gradient from the current color to the secondary color. It affects the whole canvas when there is no selection, or the selected area when a selection exists. |

Bucket and Gradient perform their own fill and gradient operations. The Shape group's **Outline/Fill** option does not change their behavior.

## Picker Group

| Subtool | Purpose and operation |
|---|---|
| **Color Picker** | Tap the canvas to sample the composited canvas color and make it the current color. Sampling a transparent pixel does not replace the current color. |

## Select Group

| Subtool | Purpose and operation |
|---|---|
| **Marquee** | Drag on the canvas to create a rectangular selection. Tapping without dragging clears the current selection. |
| **Magic Wand** | Tap a pixel to select its connected region of similar colors on the active layer. Adjust **Magic Wand Tolerance** from 0 to 255; higher values include a wider range of similar colors. |
| **Color Select** | Tap a color on the active layer. On release, all pixels on that layer matching the sampled color within the tolerance are selected, whether or not they are connected. The options panel shows the sampled color, provides **Color Tolerance** (0–255), and offers **Replace Color** to replace the target with the current color. |
| **Selection Brush** | Paint to add to or remove from the selection. Adjust brush size and round/square shape, and switch between **Add** and **Subtract** modes. |

The Select group's options panel also provides selection actions:

- **Select All, Deselect, Invert**: create, clear, or invert the current selection.
- **Copy, Cut, Paste**: operate on the current selection. Pasting creates a new selection around the pasted content.
- **Replace Color**: available only with Color Select; sample a target color first.

## Move Group

| Subtool | Purpose and operation |
|---|---|
| **Move** | Drag to move pixels in the current selection. With no selection, drag to move the non-transparent content of the active layer. Pixels moved beyond the canvas edge are clipped. |

## Text Group

| Subtool | Purpose and operation |
|---|---|
| **Text** | Tap a canvas position to open the text dialog, enter text, and set its size (6–48 px). Confirm to draw the text on the active layer using the current drawing color. |

## Isometric Group

Line-based isometric subtools use integer-slope snapping. Multi-stage tools advance to the next stage after each drag is released.

| Subtool | Purpose and operation |
|---|---|
| **Iso Line** | Drag to draw a line with integer-slope snapping, useful for edges in an isometric view. |
| **Iso Vertical** | First drag defines an isometric edge; the second drag sets depth along the vertical direction to form a parallelogram. |
| **Iso Horizontal** | First drag defines an isometric edge; the second drag sets depth along the horizontal direction to form a parallelogram. |
| **Iso Plane** | Use two drags: define one edge of the plane, then set its depth in the other direction to draw an isometric plane. |
| **Iso Cube** | Use three drags to define the base edge, depth, and height, in that order, and draw an isometric cube outline. |

The Isometric group supports brush-size adjustment and quick selection of palette colors.

## Line Group

| Subtool | Purpose and operation |
|---|---|
| **Line** | Drag to draw a line. Choose **Free**, **Integer Slope**, or **15° Steps** snapping, and adjust the line brush size. |
| **Arc** | Use two drags: the first defines the start and end points; the second adjusts the control point to change the bend. |
| **Curve** | Use three drags: the first defines the endpoints, and the second and third set the two control points of a Bézier curve. |

The Line group supports line brush-size adjustment and quick palette-color selection. Arc and Curve use staged control-point gestures.

## Shape Group

| Subtool | Purpose and operation |
|---|---|
| **Rectangle** | Drag to define the rectangle's bounds. |
| **Ellipse** | Drag to define the ellipse's bounding rectangle. |
| **Circle** | Drag from the center to define the circle's extent. The radius is determined by the larger of the horizontal and vertical drag distances. |
| **Polygon** | Place vertices in sequence. Three or more vertices form a closed polygon; existing vertices can also be dragged to reshape it. |

The Shape group lets you switch between **Outline** and **Fill**, adjust the outline brush size, and quickly select a palette color. Polygon follows the same outline/fill setting.

## Common Options

- **Brush size**: 1–64 pixels for tools that support it.
- **Brush shape**: choose round or square where supported. The Selection Brush uses the same shape option.
- **Perfect Pixel**: affects one-pixel Pen and Eraser strokes only; it does not affect the other brush tools.
- **Palette swatches**: quickly change the current color. The groups that show swatches depend on the selected tool's options.
- **Selection constraints**: a selection can constrain drawing, filling, gradients, and color replacement. Move uses the selection to determine which pixels to move.

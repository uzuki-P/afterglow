package my.id.uzuki_p.afterglow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import my.id.uzuki_p.afterglow.faces.Face
import my.id.uzuki_p.afterglow.faces.FaceState
import java.time.LocalDateTime

internal enum class CollectionFilter { All, New, Saved }

private val additions = Face.Tesseract..Face.Aurora

@Composable
internal fun SaveButton(face: Face, saved: Boolean, color: Color, onClick: () -> Unit) {
    Canvas(Modifier.size(48.dp).clip(CircleShape)
        .semantics { contentDescription = if (saved) "Remove ${face.label} from saved" else "Save ${face.label}" }
        .toggleable(saved, role = Role.Checkbox) { onClick() }.padding(13.dp)) {
        val w = size.width
        val heart = Path().apply {
            moveTo(.5f*w,.89f*w)
            cubicTo(-.38f*w,.3f*w,.27f*w,-.12f*w,.5f*w,.26f*w)
            cubicTo(.73f*w,-.12f*w,1.38f*w,.3f*w,.5f*w,.89f*w)
            close()
        }
        if (saved) drawPath(heart,color) else drawPath(heart,Ash,style = Stroke(1.6.dp.toPx()))
    }
}

@Composable
internal fun GalleryButton(title: String, detail: String, accent: Color, body: TextStyle, note: TextStyle,
                          modifier: Modifier = Modifier, open: () -> Unit) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(20.dp))
        .background(Soot).clickable(role = Role.Button, onClick = open).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.size(20.dp)) {
            val d = size.width * .42f
            for (i in 0..3) drawRoundRect(accent,
                androidx.compose.ui.geometry.Offset((i%2)*(size.width-d),(i/2)*(size.width-d)),
                androidx.compose.ui.geometry.Size(d,d), androidx.compose.ui.geometry.CornerRadius(d*.28f))
        }
        Text(title, style = body, modifier = Modifier.weight(1f))
        Text(detail, style = note.copy(color = accent))
        Arrow(1)
    }
}

@Composable
internal fun Gallery(
    face: Face, accent: Accent, heading: TextStyle, note: TextStyle,
    saved: Set<Face>, filter: CollectionFilter, grid: LazyGridState,
    onFilter: (CollectionFilter) -> Unit, onSave: (Face) -> Unit, onClose: () -> Unit,
    onFace: (Face) -> Unit,
) {
    val color = Color(accent.color)
    val faces = when (filter) {
        CollectionFilter.All -> Face.entries
        CollectionFilter.New -> Face.entries.filter { it in additions }
        CollectionFilter.Saved -> Face.entries.filter { it in saved }
    }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(Color(0xff10111e)).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClose)
                .semantics { contentDescription = "Back to preview" }, contentAlignment = Alignment.Center) {
                Arrow(-1)
            }
            Text("Clock faces", style = heading, modifier = Modifier.weight(1f))
            Text(faces.size.toString(),
                style = note.copy(color = color, fontSize = 18.sp), modifier = Modifier.padding(end = 12.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(CircleShape).background(Soot).padding(4.dp)) {
            CollectionFilter.entries.forEach { option ->
                val selected = option == filter
                Box(Modifier.weight(1f).clip(CircleShape).background(if (selected) color else Color.Transparent)
                    .selectable(selected, role = Role.Tab) {
                        onFilter(option)
                        scope.launch { grid.scrollToItem(0) }
                    }.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    Text(option.name, style = note.copy(color = if (selected) Color.Black else Bone))
                }
            }
        }
        if (faces.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(36.dp), contentAlignment = Alignment.Center) {
                Text("Tap the heart on a face to save it here.", style = note, textAlign = TextAlign.Center)
            }
        } else LazyVerticalGrid(
            columns = GridCells.Adaptive(148.dp), state = grid,
            contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(faces, key = { it.name }) { item ->
                val selected = face == item
                val shape = RoundedCornerShape(22.dp)
                Column(Modifier.clip(shape).background(Soot)
                    .border(1.5.dp, if (selected) color else Color.Transparent, shape)) {
                    Column(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) { onFace(item) }) {
                        FaceSample(item, accent)
                        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 3.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(item.label, style = note.copy(color = if (selected) color else Bone, fontSize = 16.sp),
                                modifier = Modifier.weight(1f))
                            SaveButton(item, item in saved, color) { onSave(item) }
                        }
                    }
                }
            }
        }
    }
}

/** One settled frame per tile. No AOD broadcast receivers or frame callbacks in the grid. */
@Composable
private fun FaceSample(face: Face, accent: Accent) {
    val ctx = LocalContext.current
    val renderer = remember(face) { face.renderer(ctx) }
    val state = remember(accent, face) {
        FaceState(LocalDateTime.now().withHour(21).withMinute(41), 72, false, accent.color,
            android.text.format.DateFormat.is24HourFormat(ctx), introSec = renderer.introSeconds)
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.04f).background(Color.Black).clip(RoundedCornerShape(0.dp))) {
        val canvas = drawContext.canvas.nativeCanvas
        val w = size.width * when (face) {
            Face.Spoken, Face.Orrery, Face.Draft -> .74f
            Face.Horizon, Face.Neko, Face.Peek, Face.Tide -> .8f
            else -> .89f
        }
        val h = w * 1.76f
        canvas.save()
        canvas.translate((size.width-w)/2, size.height/2 - h*.435f)
        renderer.draw(canvas,w,h,w/360f,state)
        canvas.restore()
    }
}

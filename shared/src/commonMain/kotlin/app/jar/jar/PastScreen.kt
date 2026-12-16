package app.jar.jar

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.jar.account.Notice
import app.jar.note.failure
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.Backdrop
import app.jar.ui.components.BottomBar
import app.jar.ui.components.LoadFailed
import app.jar.ui.components.Shelf
import app.jar.ui.components.Tab
import app.jar.ui.components.loading
import app.jar.ui.components.skeleton
import app.jar.ui.memoryCount
import app.jar.ui.openingDate
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.RowShape
import app.jar.ui.title
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.home_open_jar
import jar.shared.generated.resources.jar_who_count
import jar.shared.generated.resources.opened_failed
import jar.shared.generated.resources.opened_jars
import jar.shared.generated.resources.opened_jars_one
import jar.shared.generated.resources.opened_loading
import jar.shared.generated.resources.opened_none
import jar.shared.generated.resources.opened_tab_accent
import jar.shared.generated.resources.opened_tab_prefix
import jar.shared.generated.resources.opening
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** What "Opened" knows: null [openings] while the first answer is awaited. */
data class PastState(val openings: List<Opening>? = null, val error: Notice? = null)

/** Every opening there has been, by year. Read again on every look, since they only come from the server. */
class PastModel(private val jars: JarRepository, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(PastState())
    val state: StateFlow<PastState> = _state.asStateFlow()
    private var job: Job? = null

    fun refresh() {
        job?.cancel()
        _state.update { it.copy(error = null) }
        job = scope.launch {
            try {
                val all = jars.openings()
                _state.value = PastState(all)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // What was read before still shows; without it there is only the reason.
                _state.update { it.copy(error = e.failure()) }
            }
        }
    }
}

/** The years you've opened: each jar that opened, on that year's shelf, readable for good. [jars] gives them their names. */
@Composable
fun PastContent(state: PastState, jars: List<HomeJar>, onOpen: (Opening) -> Unit, onTab: (Tab) -> Unit, onRetry: () -> Unit) {
    val muted = Theme.type.body.copy(color = Theme.colors.inkMuted)
    val side = Modifier.padding(horizontal = JarDims.listPad)
    val byId = jars.associateBy { it.id }
    // One of a jar that is not in the list any more has no name to show.
    val years = state.openings?.filter { it.jarId in byId }?.groupBy { yearOf(it.openedAt) }?.toList()?.sortedByDescending { it.first }
    Backdrop {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = JarDims.tight)) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = JarDims.gap), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                item { AccentHeading(stringResource(Res.string.opened_tab_prefix), stringResource(Res.string.opened_tab_accent), side) }
                if (state.error != null) item { LoadFailed(if (years == null) stringResource(Res.string.opened_failed) + " " + state.error.text() else state.error.text(), onRetry, side) }
                when {
                    years == null -> if (state.error == null) item {
                        Column(side.loading(stringResource(Res.string.opened_loading)), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                            Box(Modifier.size(90.dp, 28.dp).skeleton())
                            Row(horizontalArrangement = Arrangement.spacedBy(JarDims.gap)) { repeat(2) { Box(Modifier.size(90.dp, 120.dp).skeleton(RoundedCornerShape(26.dp))) } }
                        }
                    }
                    years.isEmpty() -> item {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                            Image(painterResource(Res.drawable.opening), null, Modifier.height(300.dp), contentScale = ContentScale.Fit)
                            Text(stringResource(Res.string.opened_none, openingDate()), side.widthIn(max = 340.dp), style = muted.copy(textAlign = TextAlign.Center))
                        }
                    }
                    else -> years.forEach { (year, openings) ->
                        item {
                            FlowRow(side.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.Bottom) {
                                Text(year, Modifier.semantics { heading() }, style = Theme.type.display.copy(fontSize = 30.sp, lineHeight = 33.sp))
                                val count = if (openings.size == 1) stringResource(Res.string.opened_jars_one) else stringResource(Res.string.opened_jars, openings.size)
                                Text(stringResource(Res.string.jar_who_count, count, memoryCount(openings.sumOf { it.notes })), style = muted)
                            }
                        }
                        items(openings.sortedBy { byId.getValue(it.jarId).name.orEmpty().lowercase() }.chunked(PER_SHELF)) { row ->
                            Box(Modifier.fillMaxWidth()) {
                                Shelf(Modifier.padding(top = JAR * 1.3f - 8.dp))
                                Row(side.fillMaxWidth()) {
                                    row.forEach { o -> Box(Modifier.weight(1f)) { OpenedJar(byId.getValue(o.jarId), o) { onOpen(o) } } }
                                    repeat(PER_SHELF - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
            BottomBar(Tab.Opened, onTab, Modifier.padding(horizontal = JarDims.gap))
        }
    }
}

private const val PER_SHELF = 3
private val JAR = 92.dp

@Composable
private fun OpenedJar(jar: HomeJar, o: Opening, onOpen: () -> Unit) = Column(
    // The room below keeps the rounded corners off the last line.
    Modifier.fillMaxWidth().clip(RowShape).clickable(onClickLabel = stringResource(Res.string.home_open_jar, jar.title()), role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) {}.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    JarPicture(o.notes, jarLook(jar.id), "", Modifier.width(JAR))
    Spacer(Modifier.height(22.dp))
    Text(jar.title(), style = Theme.type.body.copy(lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center))
    Text(memoryCount(o.notes), style = Theme.type.small.copy(color = Theme.colors.inkMuted, textAlign = TextAlign.Center))
}

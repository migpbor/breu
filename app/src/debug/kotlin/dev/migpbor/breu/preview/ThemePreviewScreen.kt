package dev.migpbor.breu.preview

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import dev.migpbor.breu.R
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography

internal class StyleSample(@param:StringRes val name: Int, @param:StringRes val text: Int, val style: TextStyle)

internal fun BreuTypography.samples() = listOf(
    StyleSample(R.string.preview_clock, R.string.preview_clock_sample, clock),
    StyleSample(R.string.preview_module_title, R.string.library, moduleTitle),
    StyleSample(R.string.preview_book_title, R.string.preview_book_title_sample, bookTitle),
    StyleSample(R.string.preview_article_title, R.string.preview_article_title_sample, articleTitle),
    StyleSample(R.string.preview_list_title, R.string.preview_list_title_sample, listTitle),
    StyleSample(R.string.preview_book_progress, R.string.preview_book_progress_sample, bookProgress),
    StyleSample(R.string.preview_initial, R.string.preview_initial_sample, initial),
    StyleSample(R.string.preview_group_initial, R.string.preview_group_initial_sample, groupInitial),
    StyleSample(R.string.preview_first_app_name, R.string.preview_first_app_name_sample, firstAppName),
    StyleSample(R.string.preview_app_name, R.string.preview_app_name_sample, appName),
    StyleSample(R.string.preview_favorite_name, R.string.preview_favorite_name_sample, favoriteName),
    StyleSample(R.string.preview_index_letter, R.string.preview_index_letter_sample, indexLetter),
    StyleSample(R.string.preview_page_title, R.string.preview_page_title_sample, pageTitle),
    StyleSample(R.string.preview_shared_page_title, R.string.tasks, sharedPageTitle),
    StyleSample(R.string.preview_item_title, R.string.preview_list_title_sample, itemTitle),
    StyleSample(R.string.preview_section_title, R.string.preview_section_title_sample, sectionTitle),
    StyleSample(R.string.preview_filter, R.string.library_reading, filter),
    StyleSample(R.string.preview_chosen_filter, R.string.library_all, chosenFilter),
    StyleSample(R.string.preview_entry, R.string.appearance, entry),
    StyleSample(R.string.preview_strong_entry, R.string.new_page, strongEntry),
    StyleSample(R.string.preview_cover_title, R.string.preview_list_title_sample, coverTitle),
    StyleSample(R.string.preview_body, R.string.preview_text_sample, body),
    StyleSample(R.string.preview_body_small, R.string.preview_text_sample, bodySmall),
    StyleSample(R.string.preview_detail, R.string.preview_detail_sample, detail),
    StyleSample(R.string.preview_strong_detail, R.string.preview_detail_sample, strongDetail),
    StyleSample(R.string.preview_label, R.string.preview_label_sample, label),
    StyleSample(R.string.preview_caption, R.string.preview_text_sample, caption),
    StyleSample(R.string.preview_day_title, R.string.preview_text_sample, dayTitle),
    StyleSample(R.string.preview_week_day, R.string.preview_detail_sample, weekDay),
    StyleSample(R.string.preview_strong_week_day, R.string.preview_detail_sample, strongWeekDay)
)

/**
 * Every text style, first in the dark theme and then in the light one.
 *
 * @param onOpenOneAtATime opens the launcher with one open module at a time.
 * @param onOpenReticula opens the launcher in that theme.
 * @param onOpenPersiana the same.
 */
@Composable
fun ThemePreviewScreen(onOpenOneAtATime: () -> Unit, onOpenReticula: () -> Unit, onOpenPersiana: () -> Unit) {
    BreuTheme(darkTheme = true) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
        ) {
            OpenLauncher(R.string.preview_one_open, onOpenOneAtATime)
            OpenLauncher(R.string.preview_reticula, onOpenReticula)
            OpenLauncher(R.string.preview_persiana, onOpenPersiana)
            TextStyles(R.string.preview_dark_theme)
            BreuTheme(darkTheme = false) { TextStyles(R.string.preview_light_theme) }
        }
    }
}

@Composable
private fun OpenLauncher(@StringRes text: Int, onOpen: () -> Unit) = Text(
    text = stringResource(text),
    style = BreuTheme.typography.body,
    color = MaterialTheme.colorScheme.onBackground,
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .minimumInteractiveComponentSize()
            .padding(horizontal = BreuTheme.spacing.large)
)

@Composable
internal fun TextStyles(@StringRes title: Int) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.padding(BreuTheme.spacing.large),
            verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)
        ) {
            Text(
                text = stringResource(title),
                style = BreuTheme.typography.label,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            BreuTheme.typography.samples().forEach { sample ->
                Column {
                    Text(
                        text = stringResource(sample.name),
                        style = BreuTheme.typography.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(text = stringResource(sample.text), style = sample.style)
                }
            }
        }
    }
}

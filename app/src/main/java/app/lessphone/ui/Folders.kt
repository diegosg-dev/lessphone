package app.lessphone.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lessphone.R
import app.lessphone.core.AppItem

@Composable
fun FolderMenu(folder: AppItem, onChoose: () -> Unit, onBlock: (() -> Unit)?, onRename: () -> Unit, onRemove: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        CardTitle(folder.name, Modifier.padding(horizontal = Grid.edge).padding(top = 22.dp, bottom = 8.dp))
        MenuRow(stringResource(R.string.choose_apps), onClick = onChoose)
        if (onBlock != null) MenuRow(stringResource(R.string.block_for), onClick = onBlock)
        MenuRow(stringResource(R.string.rename), onClick = onRename)
        MenuRow(stringResource(R.string.remove_folder), onClick = onRemove)
    }
}

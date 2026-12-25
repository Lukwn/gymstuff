package dev.appgym.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.appgym.App
import dev.appgym.app
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** ViewModel con dependencias a mano: `val vm = appViewModel { ProgramsVm(it) }`. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (App) -> VM): VM {
    val app = LocalContext.current.app
    return viewModel(key = key, factory = viewModelFactory { initializer { create(app) } })
}

/** Flow → StateFlow mientras haya pantalla mirando. El valor inicial suele ser null = cargando. */
context(vm: ViewModel)
fun <T> Flow<T>.state(initial: T): StateFlow<T> =
    stateIn(vm.viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

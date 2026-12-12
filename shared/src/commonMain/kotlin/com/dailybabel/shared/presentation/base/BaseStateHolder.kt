package com.dailybabel.shared.presentation.base

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Marker for immutable screen state. */
interface UiState

/** Marker for one-shot navigation / snackbar events. */
interface UiEffect

/**
 * Minimal KMP StateHolder (the shared analogue of an Android `ViewModel`).
 *
 * * [state] is a hot, conflated [StateFlow] — Compose collects it directly.
 * * [effects] is a **one-shot** flow for navigation and transient feedback; it
 *   has no replay, so a recreated screen never re-fires a stale navigation.
 *
 * StateHolders never import Android types; the platform layer only supplies a
 * [CoroutineScope] (plus a dispatcher) through Koin.
 */
abstract class BaseStateHolder<S : UiState, E : UiEffect>(
    protected val scope: CoroutineScope,
    initialState: S,
) {
    private val _state = MutableStateFlow(initialState)

    val state: StateFlow<S> = _state.asStateFlow()

    private val _effects = MutableSharedFlow<E>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val effects: Flow<E> = _effects.asSharedFlow()

    val currentState: S
        get() = _state.value

    /** Replace the whole state (restoration, load completion). */
    protected fun setState(next: S) {
        _state.value = next
    }

    /** Functional update; safe against concurrent reducers. */
    protected fun updateState(reducer: (S) -> S) {
        _state.update(reducer)
    }

    /** Fire a one-shot effect; never suspends the caller. */
    protected fun emitEffect(effect: E) {
        scope.launch { _effects.emit(effect) }
    }

    /** Structured launch into the holder's scope. */
    protected fun launch(block: suspend CoroutineScope.() -> Unit): Job =
        scope.launch(block = block)
}

package com.desarrollodroide.adventurelog.feature.collections.viewmodel

import kotlinx.serialization.Serializable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionItemUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SaveNoteUseCase
import com.desarrollodroide.adventurelog.core.model.Note
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Serializable
data class NoteFormState(
    val name: String = "",
    val content: String = "",
    val date: String = "",
    val isPublic: Boolean = false,
    val isSaving: Boolean = false,
    /** Reading the note from the server before the form is shown. */
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val error: String? = null,
    val saved: Boolean = false
) {
    val canSave: Boolean get() = name.isNotBlank() && !isSaving
}

class AddEditNoteViewModel(
    private val saveNoteUseCase: SaveNoteUseCase,
    private val getCollectionItemUseCase: GetCollectionItemUseCase,
    savedStateHandle: SavedStateHandle = SavedStateHandle()
) : ViewModel() {

    private val draft = FormDraft(savedStateHandle, NoteFormState.serializer())

    private val _state = MutableStateFlow(draft.restore() ?: NoteFormState())
    val state: StateFlow<NoteFormState> = _state.asStateFlow()

    private var noteId: String? = null

    /** The note as it was read; null for a new one. */
    private var asLoaded: NoteFormState? = null

    /** Whether leaving now would lose something typed - see AddEditChecklistViewModel.hasChanges. */
    fun hasChanges(form: NoteFormState = _state.value): Boolean {
        val start = asLoaded ?: NoteFormState()
        return form.name != start.name || form.content != start.content || form.date != start.date ||
            form.isPublic != start.isPublic
    }

    /**
     * The note as the server has it now. The form used to start from the copy carried in the route,
     * and saving put that copy back over whatever had changed since (measured).
     */
    fun load(collectionId: String, id: String?) {
        if (id == null || noteId == id) return
        noteId = id
        _state.value = NoteFormState(isLoading = true)
        viewModelScope.launch {
            when (val result = getCollectionItemUseCase(collectionId) { c -> c.notes.firstOrNull { it.id == id } }) {
                is Either.Left -> _state.update { it.copy(isLoading = false, loadError = result.value) }
                is Either.Right -> {
                    val note = result.value
                    _state.value = NoteFormState(
                        name = note.name,
                        content = note.content.orEmpty(),
                        date = note.date?.substringBefore('T').orEmpty(),
                        isPublic = note.isPublic
                    ).let(::opened)
                }
            }
        }
    }

    /** What to show of a note just read: itself, or the changes made to it before the system closed the app. */
    private fun opened(read: NoteFormState): NoteFormState {
        asLoaded = read
        return draft.restore() ?: read
    }

    private fun type(change: (NoteFormState) -> NoteFormState) {
        _state.update(change)
        draft.keep(_state.value.typed())
    }

    /** Only what the person typed: the flags that say what the screen is doing are not part of it. */
    private fun NoteFormState.typed() =
        copy(isSaving = false, isLoading = false, loadError = null, error = null, saved = false)

    fun retryLoad(collectionId: String) {
        val id = noteId ?: return
        noteId = null
        load(collectionId, id)
    }

    fun onNameChange(value: String) = type { it.copy(name = value) }
    fun onContentChange(value: String) = type { it.copy(content = value) }
    fun onDateChange(value: String) = type { it.copy(date = value) }
    fun onPublicChange(value: Boolean) = type { it.copy(isPublic = value) }
    fun clearError() = _state.update { it.copy(error = null) }

    fun save(collectionId: String) {
        val form = _state.value
        if (!form.canSave) return
        _state.update { it.copy(isSaving = true, error = null) }

        viewModelScope.launch {
            val result = saveNoteUseCase(
                noteId = noteId,
                collectionId = collectionId,
                name = form.name.trim(),
                content = form.content.trim(),
                date = form.date.takeIf { it.isNotBlank() },
                isPublic = form.isPublic
            )
            when (result) {
                is Either.Right -> _state.update { it.copy(isSaving = false, saved = true) }
                is Either.Left -> _state.update {
                    it.copy(isSaving = false, error = result.value)
                }
            }
        }
    }
}

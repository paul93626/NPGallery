"""Source/resource guardrails complement JUnit, Android build and device testing."""
from pathlib import Path
import xml.etree.ElementTree as ET
r=Path(__file__).resolve().parents[1]
b=r/'app/src/main/java/com/np/gallery'
read=lambda p:(b/p).read_text(encoding='utf-8')
s=read('ui/GalleryViewModel.kt')
assert '!securePrefs.contains(KEY_HIDDEN_PASSWORD) && prefs.getBoolean(KEY_SHOW_HIDDEN, false)' in s
assert 'if (!show && hasHiddenPassword.value && showHidden.value) { lockHidden(); return@synchronized }' in s
assert 'if (showHidden.value) setShowHidden(true) else _trashItems.value = emptyList()' in s
assert 'fun lockHidden()' in s and 'hiddenLockGeneration.value += 1' in s
assert 'if (hasHiddenPassword.value && !showHidden.value)' in s
trashUi = read('ui/components/TrashDialog.kt')
assert trashUi.index('if (protectedMode && !hiddenVisible)') < trashUi.index('val trashItems by')
assert 'explorerMediaCache.clear()' in s and 'clearViewerItems()' in s
assert 'selectedTreeFolder.value = null' in s and 'explorerDisplayed.value = null' in s
assert 'generation == hiddenLockGeneration.value' in s
assert 'PublicationGuard.permits(currentGen, loadGeneration.get()' in s
assert 'snapshot.filterNot { it.isHidden }' in s
assert 'ids.filter(::selectableId)' in s
assert 'getSelectedMediaItems(): List<MediaItem> = synchronized(hiddenAccessLock)' in s
assert 'ids.mapNotNull { allKnown[it] }.filter { showHidden.value || !it.isHidden }' in s
physical = read('data/PhysicalFolderBrowser.kt')
assert 'if (isDirHidden && !showHidden) return emptyList()' in physical
assert 'isHidden = isDirHidden || file.name.startsWith' in physical
assert '(showHidden || isDirHidden ||' not in physical
assert 'generation == viewerGeneration.get()' in s and 'currentCoroutineContext().ensureActive()' in s
assert 'if (_operationSnackbar.value?.id != snackbarId && _recentUndo.value?.id != snackbarId)' in s
bounce=read('ui/components/BounceClickable.kt')
assert '.combinedClickable(' in bounce and 'Role.Button' in bounce
assert 'delay(' not in bounce and '.pointerInput(' not in bounce
assert 'LocalReducedMotion.current' in bounce
feedback=read('ui/components/OperationFeedbackHost.kt')
for x in ['calculateRecommendedTimeoutMillis','holdTimeout','recent_undo_until_next','progress.total <= 1']:
 assert x in feedback,x
assert 'withTimeoutOrNull' not in feedback
trash=read('data/TrashManager.kt')
assert trash.index('writeMoveJournal(pendingItem, "prepared")') < trash.index('srcFile.renameTo(destFile)')
assert 'private val manifestMutex = Mutex()' not in trash.split('companion object {')[0]
assert 'private val manifestMutex = Mutex()' in trash.split('companion object {')[1]
assert 'output.fd.sync()' in trash and 'recoverMoveJournals(loadBaseManifestLocked())' in trash
assert 'original' in trash and 'trash_journal_' in trash
assert 'context.filesDir' in trash and 'file.parentFile?.canonicalFile != trashDir.canonicalFile' in trash
assert 'if (file.name != ".nomedia"' not in trash, 'Empty Trash must not sweep unindexed recovery files'
video=read('ui/components/VideoPlayer.kt')
assert 'isCurrentPage && resumed && userWantsPlayback' in video
assert 'Lifecycle.Event.ON_PAUSE' in video and 'setHandleAudioBecomingNoisy(true)' in video
viewer=read('ui/screens/ViewerScreen.kt')
assert 'isSlideshowActive && resumed' in viewer
for x in ['prepareError','viewer_permission_lost','viewer_decode_failed','onError =','mayAnimate']:
 assert x in viewer,x
for p in (r/'app/src/main/res').rglob('*.xml'): ET.parse(p)
for folder in (r/'app/src/main/res').glob('values*'):
 names=set()
 for p in folder.glob('*.xml'):
  for node in ET.parse(p).getroot():
   key=(node.tag,node.get('name'))
   assert not(key[1] and key in names),(p,key)
   names.add(key)
print('PASS: hidden-session, journal ordering/recovery, semantic input, Undo/progress, lifecycle/error, XML/resource contracts')

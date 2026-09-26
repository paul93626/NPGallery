package com.np.gallery.model

import android.net.Uri

// QuickPic 및 파일관리자+ 스타일의 디렉토리 계층 트리 모델
data class FolderNode(
    val path: String,                   // 전체 상대 경로 (예: "DCIM/Camera")
    val name: String,                   // 표시 폴더명 (예: "Camera")
    val parentPath: String? = null,     // 부모 상대 경로 (루트면 null)
    val absolutePath: String = "",       // 실제 물리 절대 경로 (예: "/storage/emulated/0/DCIM/Camera")
    val coverUri: Uri? = null,          // 대표 썸네일 Uri
    val mediaCount: Int = 0,            // 직속 미디어 개수
    val depth: Int = 0,                 // 트리 깊이 (0: 루트 직속, 1: 1단계 하위, ...)
    val hasSubFolders: Boolean = false, // 하위 폴더 존재 여부 (사진 유무와 무관)
    val subFolderCount: Int = 0,        // 하위 폴더 개수
    val subFolders: List<FolderNode> = emptyList(), // 직속 하위 폴더 노드들
    val photoCount: Int = 0,            // mediaCount 중 사진 개수
    val videoCount: Int = 0             // mediaCount 중 동영상 개수
) {
    // 하위 포함 전체 미디어 개수
    val totalMediaCount: Int
        get() = mediaCount + subFolders.sumOf { it.totalMediaCount }
}

# NP Gallery R8 규칙
# Compose·Coil·Media3·AndroidX는 라이브러리에 포함된 consumer 규칙을 쓰므로 여기서는 추가하지 않는다.
# 앱 코드는 리플렉션을 쓰지 않고, JSON은 org.json(플랫폼 API)으로 직접 읽고 쓴다.

# 크래시 스택트레이스에서 파일명·줄 번호를 유지 (mapping.txt로 복원)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

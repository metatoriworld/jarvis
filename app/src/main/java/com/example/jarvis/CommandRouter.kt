package com.example.jarvis

/**
 * 음성 문장을 해석해서 실행합니다.
 * 결제·송금·삭제처럼 되돌리기 어려운 동작은 실행 전에 "네"라는 확인을 받습니다.
 */
object CommandRouter {

    private val riskyWords = listOf("결제", "구매", "송금", "전송", "보내기", "삭제", "탈퇴", "주문")
    private val confirmWords = listOf("네", "예", "응", "진행", "확인", "그래")

    private val clickRegex = Regex("(.+?)\\s*(눌러줘|눌러|클릭해줘|클릭)$")
    private val openRegex = Regex("(.+?)\\s*(열어줘|실행해줘|켜줘)$")

    // 확인을 기다리는 동작: 설명 문구와 실행할 내용
    private var pendingDescription: String? = null
    private var pendingAction: (() -> String)? = null

    fun handle(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return "잘 못 들었어요. 다시 말씀해 주세요"

        val svc = JarvisAccessibilityService.instance
            ?: return "접근성 권한이 꺼져 있어요. 설정에서 자비스를 켜 주세요"

        // 확인 대기 중이면 이 문장을 확인 답변으로 봅니다.
        val action = pendingAction
        if (action != null) {
            val description = pendingDescription.orEmpty()
            pendingAction = null
            pendingDescription = null
            return if (confirmWords.any { text.contains(it) }) {
                action()
            } else {
                "$description 취소했어요"
            }
        }

        return when {
            text == "뒤로" || text == "뒤로가기" ->
                if (svc.goBack()) "뒤로 갔어요" else "뒤로 가지 못했어요"

            text == "홈" || text == "홈으로" ->
                if (svc.goHome()) "홈 화면으로 갔어요" else "실패했어요"

            text == "최근 앱" ->
                if (svc.openRecents()) "최근 앱을 열었어요" else "실패했어요"

            text == "아래로" || text == "내려" ->
                if (svc.scroll(forward = true)) "아래로 내렸어요" else "스크롤할 곳이 없어요"

            text == "위로" || text == "올려" ->
                if (svc.scroll(forward = false)) "위로 올렸어요" else "스크롤할 곳이 없어요"

            text == "화면 읽어줘" || text == "읽어줘" ->
                svc.readVisibleText().ifBlank { "읽을 글자가 없어요" }

            text.startsWith("입력 ") -> {
                val body = text.removePrefix("입력 ").trim()
                if (svc.typeText(body)) "입력했어요" else "입력칸을 찾지 못했어요. 먼저 입력칸을 눌러 주세요"
            }

            clickRegex.matches(text) -> {
                val target = clickRegex.matchEntire(text)!!.groupValues[1].trim()
                guard(target, "$target 누르기") {
                    if (svc.clickByText(target)) "눌렀어요" else "$target 을 화면에서 찾지 못했어요"
                }
            }

            openRegex.matches(text) -> {
                val name = openRegex.matchEntire(text)!!.groupValues[1].trim()
                if (svc.openApp(name)) "$name 열었어요" else "$name 앱을 찾지 못했어요"
            }

            else -> "이렇게 말씀해 주세요. 카카오톡 열어줘, 로그인 눌러줘, 뒤로, 아래로, 입력 안녕"
        }
    }

    /** 위험한 단어가 들어 있으면 바로 실행하지 않고 확인을 먼저 받습니다. */
    private fun guard(target: String, description: String, run: () -> String): String {
        val risky = riskyWords.any { target.contains(it) }
        if (!risky) return run()

        pendingDescription = description
        pendingAction = run
        return "$description 할까요? 진행하려면 네 라고 말씀해 주세요"
    }
}

package com.rivgram.app

/** App settings. The GIPHY key is used for the GIF tab (https://developers.giphy.com). Keep it here. */
object Config {
    const val GIPHY_API_KEY = "HS5PrzpxMBiabdsq0pxNXIDCwrO7BIuc"

    // Appwrite (online messenger). The project id and the endpoint are public by design.
    // The secret server API key must NEVER be placed in the app: it is only used by appwrite/setup.py on your computer.
    const val APPWRITE_ENDPOINT = "https://fra.cloud.appwrite.io/v1"
    const val APPWRITE_PROJECT = "6b0d2ad700371b8dcb6b"

    // Rivgram assistant (gateway that speaks the OpenAI and the Anthropic protocols). Keep this key: the source is not published yet.
    // Later move it to a server function so that the key is not inside the app.
    // Updates come from GitHub Releases. GITHUB_REPO is "owner/repository" (fill it in once).
    // The token is only needed for a private repository; give it read access to that repository only.
    const val GITHUB_REPO = "Rivgram/Rivgram"
    const val GITHUB_TOKEN = ""

    const val AI_API_KEY = "coa_db20836d93a2a5374fc8d3518b28a066"
    const val AI_MODEL = "gpt-6-luna"
    const val AI_OPENAI_BASE = "https://coarena.ai/api/v1"
    const val AI_ANTHROPIC_BASE = "https://coarena.ai/api"
}

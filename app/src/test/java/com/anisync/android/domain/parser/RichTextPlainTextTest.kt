package com.anisync.android.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class RichTextPlainTextTest {

    @Test
    fun `a spoiler crossing paragraphs stays out of the excerpt`() {
        val html = "<p>Rant</p>\n<p><span class='markdown_spoiler'><span>first line<br />\nsecond line</p>\n" +
            "<p>middle</p>\n<p>last</span></span></p>"

        assertEquals("Rant", RichTextPlainText.excerpt(html))
    }

    @Test
    fun `raw markers left by asHtml stay out of the excerpt`() {
        val html = "<p>Thoughts</p>\n<p>~! secret one</p>\n<p>secret two!~</p>\n<p>Bye</p>"

        assertEquals("Thoughts Bye", RichTextPlainText.excerpt(html))
    }

    @Test
    fun `an inline spoiler leaves the sentence around it`() {
        val html = "<p>It ends <span class='markdown_spoiler'><span>{Finale}badly</span></span>, sadly.</p>"

        assertEquals("It ends , sadly.", RichTextPlainText.excerpt(html))
    }

    @Test
    fun `a post asHtml fenced into a code block keeps its spoiler hidden`() {
        val html = "<pre><code>Intro line\n&lt;span class='markdown_spoiler'&gt;&lt;span&gt;hidden words" +
            "&lt;/span&gt;&lt;/span&gt;\nOutro</code></pre>"

        val excerpt = RichTextPlainText.excerpt(html)
        assertEquals(false, excerpt.contains("hidden"))
        assertEquals(true, excerpt.contains("Intro line"))
        assertEquals(true, excerpt.contains("Outro"))
    }

    @Test
    fun `an opener swallowed into the language token still hides what follows`() {
        val html = "<pre><code class=\"language-&lt;span class=&#039;markdown_spoiler&#039;&gt;&lt;span&gt;{Ending}\">\n" +
            "the hidden quote&lt;/span&gt;&lt;/span&gt;\nOutro</code></pre>"

        val excerpt = RichTextPlainText.excerpt(html)
        assertEquals(false, excerpt.contains("hidden"))
        assertEquals(true, excerpt.contains("Outro"))
    }

    @Test
    fun `blank input gives an empty excerpt`() {
        assertEquals("", RichTextPlainText.excerpt("  "))
    }

    @Test
    fun `video-only post strips browser fallback text and extracts video url`() {
        val html = "<p><video controls=\"\" autoplay=\"\" loop=\"\" muted=\"\">" +
            "<source src=\"https://files.catbox.moe/clip.webm\" type=\"video/webm\">" +
            "Your browser does not support the video tag.</video></p>"

        val preview = RichTextPlainText.preview(html)
        assertEquals("", preview.text)
        assertEquals("", RichTextPlainText.excerpt(html))
        assertEquals(
            RichTextPreviewMedia.Video(url = "https://files.catbox.moe/clip.webm", count = 1),
            preview.media
        )
    }

    @Test
    fun `text plus video keeps caption and drops browser fallback text`() {
        val html = "<p>This sakuga cut is unreal</p>" +
            "<p><video controls><source src=\"https://files.catbox.moe/cut.webm\">" +
            "Your browser does not support the video tag.</video></p>"

        val preview = RichTextPlainText.preview(html)
        assertEquals("This sakuga cut is unreal", preview.text)
        assertEquals(
            RichTextPreviewMedia.Video(url = "https://files.catbox.moe/cut.webm", count = 1),
            preview.media
        )
    }

    @Test
    fun `multiple videos report video count`() {
        val html = "<video><source src=\"https://files.catbox.moe/a.webm\">Your browser does not support the video tag.</video>" +
            "<video><source src=\"https://files.catbox.moe/b.webm\">Your browser does not support the video tag.</video>"

        val preview = RichTextPlainText.preview(html)
        assertEquals("", preview.text)
        assertEquals(
            RichTextPreviewMedia.Video(url = "https://files.catbox.moe/a.webm", count = 2),
            preview.media
        )
    }

    @Test
    fun `image-only and multi-image posts extract upgraded thumbnail url and count`() {
        val html = "<p><img src=\"http://i.imgur.com/one.png\" /><img src=\"https://i.imgur.com/two.jpg\" /></p>"

        val preview = RichTextPlainText.preview(html)
        assertEquals("", preview.text)
        assertEquals(
            RichTextPreviewMedia.Image(url = "https://i.imgur.com/one.png", isGif = false, count = 2),
            preview.media
        )
    }

    @Test
    fun `gif image detects gif extension ignoring query params`() {
        val html = "<p><img src=\"https://media.tenor.com/react.GIF?itemid=42\" /></p>"

        val preview = RichTextPlainText.preview(html)
        assertEquals("", preview.text)
        assertEquals(
            RichTextPreviewMedia.Image(url = "https://media.tenor.com/react.GIF?itemid=42", isGif = true, count = 1),
            preview.media
        )
    }

    @Test
    fun `youtube embed extracts video id and mqdefault thumbnail`() {
        val html = "<div class=\"youtube\" id=\"dQw4w9WgXcQ\"></div>"

        val preview = RichTextPlainText.preview(html)
        assertEquals("", preview.text)
        assertEquals(
            RichTextPreviewMedia.YouTube(
                videoId = "dQw4w9WgXcQ",
                thumbnailUrl = "https://img.youtube.com/vi/dQw4w9WgXcQ/mqdefault.jpg",
                count = 1
            ),
            preview.media
        )
    }

    @Test
    fun `spoiler-only post returns spoiler media with custom label and never leaks body`() {
        val html = "<p><span class='markdown_spoiler'><span>{Episode 12 ending}The villain wins!</span></span></p>"

        val preview = RichTextPlainText.preview(html)
        assertEquals("", preview.text)
        assertEquals(RichTextPreviewMedia.Spoiler(label = "Episode 12 ending"), preview.media)
    }

    @Test
    fun `media nested inside a spoiler never leaks its thumbnail`() {
        val html = "<p><span class='markdown_spoiler'><span><img src=\"https://i.imgur.com/secret.png\" /></span></span></p>"

        val preview = RichTextPlainText.preview(html)
        assertEquals("", preview.text)
        assertEquals(RichTextPreviewMedia.Spoiler(label = null), preview.media)
    }

    @Test
    fun `a body seen before is answered from memory`() {
        val html = "<p>Seen twice</p><video><source src=\"https://files.catbox.moe/a.webm\"></video>"

        val first = RichTextPlainText.preview(html)
        assertSame(first, RichTextPlainText.preview(html))
        assertEquals("Seen twice", RichTextPlainText.excerpt(html))
    }

    @Test
    fun `text plus spoiler keeps visible text without forcing spoiler placeholder`() {
        val html = "<p>Thoughts on ep 12</p><p><span class='markdown_spoiler'><span>secret twist</span></span></p>"

        val preview = RichTextPlainText.preview(html)
        assertEquals("Thoughts on ep 12", preview.text)
        assertEquals(null, preview.media)
    }
}

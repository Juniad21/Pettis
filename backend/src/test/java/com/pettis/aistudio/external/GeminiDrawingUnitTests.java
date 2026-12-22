package com.pettis.aistudio.external;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pettis.common.storage.ImageBytes;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Turning the drawing of a text model into a picture. Nothing here reaches Google. */
class GeminiDrawingUnitTests {

    private static final String RED = "<svg viewBox=\"0 0 1024 1024\"><defs><linearGradient id=\"a\">"
            + "<stop offset=\"0\" stop-color=\"#ff0000\"/><stop offset=\"1\" stop-color=\"#ff0000\"/></linearGradient></defs>"
            + "<rect width=\"1024\" height=\"1024\" fill=\"url(#a)\"/></svg>";

    @Test
    void drawsAPngFromAnAnswerWithWordsAroundIt() throws Exception {
        byte[] png = GeminiDrawingService.toPng(GeminiDrawingService.cleanSvg("Here it is:\n```svg\n" + RED + "\n```"));
        assertEquals("image/png", ImageBytes.sniff(png));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertEquals(1024, image.getWidth());
        assertEquals(0xFFFF0000, image.getRGB(512, 512));
    }

    @Test
    void refusesAnythingThatIsNotPlainShapes() {
        for (String bad : new String[] {"<script>x</script>", "<image x=\"1\"/>", "<use href=\"#a\"/>",
                "<rect fill=\"url(http://evil.test/a)\"/>", "<foreignObject/>", "<!ENTITY x>"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> GeminiDrawingService.cleanSvg("<svg viewBox=\"0 0 1 1\">" + bad + "</svg>"), bad);
        }
    }

    @Test
    void refusesAnAnswerWithoutADrawing() {
        assertThrows(IllegalArgumentException.class, () -> GeminiDrawingService.cleanSvg("Sorry, I cannot draw that."));
        assertThrows(IllegalArgumentException.class, () -> GeminiDrawingService.cleanSvg(null));
        assertTrue(GeminiDrawingService.cleanSvg(RED).contains("xmlns="));
    }
}

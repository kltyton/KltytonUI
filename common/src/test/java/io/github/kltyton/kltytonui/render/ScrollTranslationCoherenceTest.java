package io.github.kltyton.kltytonui.render;

import io.github.kltyton.kltytonui.init.Document;
import io.github.kltyton.kltytonui.init.Element;
import io.github.kltyton.kltytonui.layout.Position;
import io.github.kltyton.kltytonui.webapi.TestDocumentFactory;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScrollTranslationCoherenceTest {

    @Test
    void scrollbarImmediateScrollMarksCommitLayoutAndKeepsPixelatedAndNormalSiblingsAligned() {
        Document document = TestDocumentFactory.createDocument();
        document.body.setAttribute("style", "width: 320px; height: 240px; margin: 0; padding: 0;");

        Element scroller = new Element(document, "div");
        scroller.setAttribute("style",
                "width: 240px; height: 120px; overflow-y: auto; display: flex; flex-direction: column;");
        document.body.appendChild(scroller);

        Element row = new Element(document, "div");
        row.setAttribute("style", "display: flex; flex-direction: row; height: 40px; flex-shrink: 0;");
        scroller.appendChild(row);

        Element pixelatedIcon = new Element(document, "div");
        pixelatedIcon.setAttribute("style", "width: 32px; height: 32px; image-rendering: pixelated;");
        row.appendChild(pixelatedIcon);

        Element label = new Element(document, "div");
        label.setAttribute("style", "width: 100px; height: 32px;");
        label.setTextContent("Item");
        row.appendChild(label);

        Element spacer = new Element(document, "div");
        spacer.setAttribute("style", "height: 400px; flex-shrink: 0;");
        scroller.appendChild(spacer);

        document.commitPendingStyleRecalcForRender();
        document.commitRenderState();
        LayoutCommit.commit(document);

        assertTrue(Position.usesDevicePixelSnappedPaint(pixelatedIcon));
        Rect initialIconRect = pixelatedIcon.getRenderer().getCommittedRectIfValid();
        Rect initialLabelRect = label.getRenderer().getCommittedRectIfValid();
        assertNotNull(initialIconRect);
        assertNotNull(initialLabelRect);
        assertEquals(initialLabelRect.position.y, initialIconRect.position.y, 0.5d);

        // 1. Scrollbar drag immediate scroll must mark COMMIT_LAYOUT so committed rects update immediately.
        scroller.setScrollTopImmediateForTesting(120.0d);
        assertTrue(scroller.hasDirtyFlag(Drawer.COMMIT_LAYOUT),
                "setScrollImmediate must mark COMMIT_LAYOUT so descendants do not keep stale committedRect");

        document.commitRenderState();
        Rect afterDragIconRect = pixelatedIcon.getRenderer().getCommittedRectIfValid();
        Rect afterDragLabelRect = label.getRenderer().getCommittedRectIfValid();
        assertNotNull(afterDragIconRect);
        assertNotNull(afterDragLabelRect);
        assertEquals(initialLabelRect.position.y - 120.0d, afterDragLabelRect.position.y, 0.5d);
        assertEquals(afterDragLabelRect.position.y, afterDragIconRect.position.y, 0.5d);

        // 2. Subsequent smooth wheel step must keep pixelated and non-pixelated siblings aligned.
        scroller.setScrollTop(160.0d);
        assertTrue(document.stepScrollRender());
        LayoutCommit.commitScrollTranslation(document, document.getScrollShifts());

        Rect afterWheelIconRect = pixelatedIcon.getRenderer().getCommittedRectIfValid();
        Rect afterWheelLabelRect = label.getRenderer().getCommittedRectIfValid();
        assertNotNull(afterWheelIconRect);
        assertNotNull(afterWheelLabelRect);
        assertEquals(afterWheelLabelRect.position.y, afterWheelIconRect.position.y, 1.0d);
        assertEquals(initialLabelRect.position.y - scroller.getScrollTop(), afterWheelLabelRect.position.y, 0.5d);
    }

    @Test
    void commitScrollTranslationRebuildsStaleCommittedRectWhenPriorScrollWasUncommitted() {
        Document document = TestDocumentFactory.createDocument();
        document.body.setAttribute("style", "width: 320px; height: 240px; margin: 0; padding: 0;");

        Element scroller = new Element(document, "div");
        scroller.setAttribute("style",
                "width: 240px; height: 120px; overflow-y: auto; display: flex; flex-direction: column;");
        document.body.appendChild(scroller);

        Element row = new Element(document, "div");
        row.setAttribute("style", "display: flex; flex-direction: row; height: 40px; flex-shrink: 0;");
        scroller.appendChild(row);

        Element pixelatedIcon = new Element(document, "div");
        pixelatedIcon.setAttribute("style", "width: 32px; height: 32px; image-rendering: pixelated;");
        row.appendChild(pixelatedIcon);

        Element label = new Element(document, "div");
        label.setAttribute("style", "width: 100px; height: 32px;");
        label.setTextContent("Item");
        row.appendChild(label);

        Element spacer = new Element(document, "div");
        spacer.setAttribute("style", "height: 400px; flex-shrink: 0;");
        scroller.appendChild(spacer);

        document.commitPendingStyleRecalcForRender();
        document.commitRenderState();
        LayoutCommit.commit(document);
        double initialY = label.getRenderer().getCommittedRect().position.y;

        // Simulate an uncommitted direct scroll jump followed by a small smooth scroll step.
        scroller.scrollTop = 100.0d;
        scroller.targetScrollTop = 100.0d;
        scroller.getRenderer().invalidateScrollVersion();

        long preStepVersion = scroller.getRenderer().getScrollVersion();
        scroller.scrollTop = 110.0d;
        scroller.targetScrollTop = 110.0d;
        scroller.getRenderer().invalidateScrollVersion();

        LayoutCommit.commitScrollTranslation(document,
                List.of(new Document.ScrollShift(scroller, 0.0d, 10.0d, preStepVersion)));

        Rect iconRect = pixelatedIcon.getRenderer().getCommittedRectIfValid();
        Rect labelRect = label.getRenderer().getCommittedRectIfValid();
        assertNotNull(iconRect);
        assertNotNull(labelRect);
        assertEquals(initialY - 110.0d, labelRect.position.y, 0.5d,
                "Non-pixelated sibling must rebuild from current scrollTop instead of translating stale committedRect");
        assertEquals(labelRect.position.y, iconRect.position.y, 1.0d,
                "Pixelated and non-pixelated siblings must stay on the same scroll coordinate baseline");
    }
}

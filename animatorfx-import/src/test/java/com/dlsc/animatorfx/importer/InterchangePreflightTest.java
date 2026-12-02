package com.dlsc.animatorfx.importer;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InterchangePreflightTest {

    @Test
    void rejectsSvgDtdExternalResourcesAndOverdeepTreesBeforeDomImport() {
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(
                "<!DOCTYPE svg [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><svg xmlns='http://www.w3.org/2000/svg'>&x;</svg>")));
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(
                "<svg xmlns='http://www.w3.org/2000/svg'><image href='https://example.invalid/a.png'/></svg>")));
        String deep = "<svg xmlns='http://www.w3.org/2000/svg'>" + "<g>".repeat(65) + "</g>".repeat(65) + "</svg>";
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(deep)));
    }

    @Test
    void boundsSvgUseExpansionAndAcceptsSmallConfinedInput() throws Exception {
        InterchangePreflight.svg(bytes("<svg xmlns='http://www.w3.org/2000/svg'><rect id='shape'/>"
                + "<use href='#shape'/></svg>"));
        StringBuilder xml = new StringBuilder("<svg xmlns='http://www.w3.org/2000/svg'>");
        for (int i = 0; i < 10; i++) xml.append("<g id='g").append(i).append("'>"
                + "<use href='#g").append(i == 0 ? 0 : i - 1).append("'/><use href='#g")
                .append(i == 0 ? 0 : i - 1).append("'/></g>");
        xml.append("</svg>");
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(xml.toString())));
    }

    @Test
    void rejectsAcyclicRepeatedUseExpansionAndChecksAggregateBoundary() throws Exception {
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(binaryUseDag(13))));
        InterchangePreflight.svg(bytes(repeatedUseSvg(512, 0)));
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(repeatedUseSvg(512, 1))));
    }

    @Test
    void svgGroupUsesCountOrdinaryDescendantsAtAggregateBoundary() throws Exception {
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(groupUses(100, 300))));
        InterchangePreflight.svg(bytes(groupUses(126, 32)));
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(groupUses(127, 32))));
        var imported = SvgImporter.read(new java.io.ByteArrayInputStream(bytes(groupUses(126, 32))), "boundary");
        assertEquals(4096, com.dlsc.animatorfx.model.Layers.flatten(imported.file().animation()).size());
    }

    private static String groupUses(int children, int uses) {
        return "<svg xmlns='http://www.w3.org/2000/svg'><defs><g id='group'>"
                + "<rect width='1' height='1'/>".repeat(children)
                + "</g></defs>" + "<use href='#group'/>".repeat(uses) + "</svg>";
    }

    @Test
    void svgBudgetCountsReferencedClipGeometryAndStyleForms() {
        for (String clip : List.of("clip-path='url(#clip)'", "style=\"clip-path:url('#clip')\"")) {
            assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(clippedSvg(clip, true, 300))));
        }
    }

    @Test
    void svgBudgetChecksDirectRootClipWorkWithoutUseReferences() throws Exception {
        for (String clip : List.of("clip-path='url(#clip)'", "style=\"clip-path:url('#clip')\"")) {
            assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(clippedSvg(clip, false, 41))));
            InterchangePreflight.svg(bytes(clippedSvg(clip, false, 40)));
        }
    }

    @Test
    void svgBudgetSkipsNonRenderedMetadataSubtreesLikeTheNativeConverter() throws Exception {
        String metadata = "<svg xmlns='http://www.w3.org/2000/svg'><defs><g id='group'>"
                + "<title><g><rect/></g></title><desc>description</desc><metadata><g><rect/></g></metadata>"
                + "<rect width='1' height='1'/></g></defs>" + "<use href='#group'/>".repeat(600) + "</svg>";
        InterchangePreflight.svg(bytes(metadata));
        var imported = SvgImporter.read(new java.io.ByteArrayInputStream(bytes(metadata)), "metadata");
        assertEquals(1800, com.dlsc.animatorfx.model.Layers.flatten(imported.file().animation()).size());
    }

    @Test
    void svgBudgetIncludesRootWrapperWithoutChangingTrustedImporterLimits() throws Exception {
        String wrapped = groupUses(126, 32).replace("<svg xmlns=", "<svg opacity='0.5' xmlns=");
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.svg(bytes(wrapped)));
        var trusted = SvgImporter.read(new java.io.ByteArrayInputStream(bytes(wrapped)), "trusted");
        assertEquals(4097, com.dlsc.animatorfx.model.Layers.flatten(trusted.file().animation()).size());
    }

    private static String clippedSvg(String clip, boolean referenced, int copies) {
        String rectangle = "<rect width='1' height='1' " + clip + "/>";
        return "<svg xmlns='http://www.w3.org/2000/svg'><defs><clipPath id='clip'>"
                + "<rect width='1' height='1'/>".repeat(100) + "</clipPath>"
                + (referenced ? "<g id='group'>" + rectangle + "</g>" : "") + "</defs>"
                + (referenced ? "<use href='#group'/>" : rectangle).repeat(copies) + "</svg>";
    }

    @Test
    void rejectsCyclicAndExponentialLottiePrecompositionsBeforeThirdPartyParsing() {
        String cyclic = lottie(List.of(
                "{\"id\":\"a\",\"layers\":[{\"ty\":0,\"refId\":\"a\"}]}"),
                "[{\"ty\":0,\"refId\":\"a\"}]");
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.lottie(bytes(cyclic)));

        List<String> assets = new ArrayList<>();
        assets.add("{\"id\":\"a0\",\"layers\":[{\"ty\":1},{\"ty\":1}]}");
        for (int i = 1; i < 20; i++) {
            assets.add("{\"id\":\"a" + i + "\",\"layers\":[{\"ty\":0,\"refId\":\"a" + (i - 1)
                    + "\"},{\"ty\":0,\"refId\":\"a" + (i - 1) + "\"}]}");
        }
        assertThrows(java.io.IOException.class, () -> InterchangePreflight.lottie(bytes(lottie(assets,
                "[{\"ty\":0,\"refId\":\"a19\"}]"))));
    }

    private static String lottie(List<String> assets, String layers) {
        return "{\"v\":\"5.0.0\",\"w\":100,\"h\":100,\"fr\":60,\"ip\":0,\"op\":60,"
                + "\"assets\":[" + String.join(",", assets) + "],\"layers\":" + layers + "}";
    }

    private static String binaryUseDag(int levels) {
        StringBuilder xml = new StringBuilder("<svg xmlns='http://www.w3.org/2000/svg'><defs><g id='g0'><rect/></g>");
        for (int i = 1; i <= levels; i++) {
            xml.append("<g id='g").append(i).append("'><use href='#g").append(i - 1)
                    .append("'/><use href='#g").append(i - 1).append("'/></g>");
        }
        return xml.append("</defs><use href='#g").append(levels).append("'/></svg>").toString();
    }

    private static String repeatedUseSvg(int pairUses, int leafUses) {
        StringBuilder xml = new StringBuilder("<svg xmlns='http://www.w3.org/2000/svg'><defs>"
                + "<g id='leaf'><rect/></g><g id='pair'><use href='#leaf'/><use href='#leaf'/></g></defs>");
        for (int i = 0; i < pairUses; i++) xml.append("<use href='#pair'/>");
        for (int i = 0; i < leafUses; i++) xml.append("<use href='#leaf'/>");
        return xml.append("</svg>").toString();
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}

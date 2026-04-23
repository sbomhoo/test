package com.example.thirteenf.service;

import com.example.thirteenf.model.SecHolding;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

@Component
public class ThirteenFParser {

  public List<SecHolding> parse(String xml) {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      Document document = factory.newDocumentBuilder()
          .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

      NodeList nodes = document.getElementsByTagNameNS("*", "infoTable");
      if (nodes.getLength() == 0) {
        nodes = document.getElementsByTagName("infoTable");
      }

      List<SecHolding> holdings = new ArrayList<>();
      for (int i = 0; i < nodes.getLength(); i++) {
        Element infoTable = (Element) nodes.item(i);
        holdings.add(new SecHolding(
            text(infoTable, "nameOfIssuer"),
            text(infoTable, "titleOfClass"),
            text(infoTable, "cusip"),
            number(text(infoTable, "value")),
            number(text(infoTable, "sshPrnamt"))
        ));
      }
      return holdings;
    } catch (Exception e) {
      return List.of();
    }
  }

  private static String text(Element parent, String tagName) {
    NodeList nodes = parent.getElementsByTagNameNS("*", tagName);
    if (nodes.getLength() == 0) {
      nodes = parent.getElementsByTagName(tagName);
    }
    if (nodes.getLength() == 0) {
      return "";
    }
    Node node = nodes.item(0);
    return node.getTextContent().trim();
  }

  private static long number(String value) {
    if (value == null || value.isBlank()) {
      return 0;
    }
    return Long.parseLong(value.replaceAll("[^0-9]", ""));
  }
}

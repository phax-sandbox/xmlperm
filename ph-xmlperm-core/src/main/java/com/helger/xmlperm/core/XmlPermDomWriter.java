/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlperm.core;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Writes a DOM document as UTF-8. This replaces the JDK identity transformer, which is about half
 * as fast, and creates the same bytes, except where the JDK output is wrong (see below).
 * <p>
 * Output rules, taken from the JDK serialiser:
 * <ul>
 * <li>Text: <code>&amp;</code>, <code>&lt;</code>, <code>&gt;</code> and CR are escaped.</li>
 * <li>Attribute values: additionally <code>"</code>, LF and TAB.</li>
 * <li>Text and attribute values: U+007F to U+009F and all characters outside the BMP are written
 * as decimal character references.</li>
 * <li>Comments and processing instructions are written as they are. A CDATA section containing
 * <code>]]&gt;</code> is split, an empty CDATA section is omitted.</li>
 * <li>Elements without children are written as <code>&lt;x/&gt;</code>.</li>
 * <li>Namespace declarations are written before the other attributes, in DOM order. The namespace
 * of the document element is declared first.</li>
 * </ul>
 * <p>
 * Namespace fix-up: mutated nodes (renamed, wrapped, inserted) may use a prefix or namespace that
 * is not declared. Each element and attribute gets a declaration if its prefix is not bound to its
 * namespace URI at that point. If the prefix is already declared on the same element for another
 * URI, that declaration is changed (like the JDK does), unless an attribute of the element uses
 * the prefix - then a new prefix <code>ns&lt;n&gt;</code> is used. The JDK changes the declaration
 * in that case too, which silently moves the attribute into another namespace.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class XmlPermDomWriter
{
  @NonNull
  private static byte [] _ascii (@NonNull final String sASCII)
  {
    return sASCII.getBytes (StandardCharsets.US_ASCII);
  }

  @NonNull
  private static boolean [] _createSafeTable (final byte @NonNull [] @NonNull [] aEscapes)
  {
    final boolean [] ret = new boolean [256];
    for (int i = 0; i < 256; ++i)
      ret[i] = i >= 128 ? i != 0xc2 && i < 0xf0 : aEscapes[i] == null;
    return ret;
  }

  private static final byte [] XML_DECLARATION = _ascii ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
  private static final int BUFFER_SIZE = 16 * 1024;

  private static final byte [] CDATA_START = _ascii ("<![CDATA[");
  private static final byte [] CDATA_END = _ascii ("]]>");
  private static final byte [] COMMENT_START = _ascii ("<!--");
  private static final byte [] COMMENT_END = _ascii ("-->");
  private static final byte [] PI_START = _ascii ("<?");
  private static final byte [] PI_END = _ascii ("?>");
  private static final byte [] ATTR_START = _ascii ("=\"");
  private static final byte [] EMPTY_ELEMENT_END = _ascii ("/>");
  private static final byte [] END_TAG_START = _ascii ("</");

  // The replacement of each ASCII character, null if it is written as it is
  private static final byte [] [] TEXT_ESCAPES = new byte [128] [];
  private static final byte [] [] ATTR_ESCAPES = new byte [128] [];
  static
  {
    for (final byte [] [] aEscapes : new byte [] [] [] { TEXT_ESCAPES, ATTR_ESCAPES })
    {
      aEscapes['&'] = _ascii ("&amp;");
      aEscapes['<'] = _ascii ("&lt;");
      aEscapes['>'] = _ascii ("&gt;");
      aEscapes['\r'] = _ascii ("&#13;");
      aEscapes[0x7f] = _ascii ("&#127;");
    }
    ATTR_ESCAPES['"'] = _ascii ("&quot;");
    ATTR_ESCAPES['\n'] = _ascii ("&#10;");
    ATTR_ESCAPES['\t'] = _ascii ("&#9;");
  }

  // For each byte value: true if it can be copied as it is. False for the bytes with an escape and
  // for the UTF-8 lead bytes of characters that may need a character reference (0xC2 for U+0080 to
  // U+009F, 0xF0 to 0xF7 for characters outside the BMP).
  private static final boolean [] TEXT_SAFE = _createSafeTable (TEXT_ESCAPES);
  private static final boolean [] ATTR_SAFE = _createSafeTable (ATTR_ESCAPES);

  private final OutputStream m_aOS;
  private final byte [] m_aBuf = new byte [BUFFER_SIZE];
  private int m_nBufLen;

  // The namespace bindings in scope, as a stack
  private String [] m_aNsPrefix = new String [32];
  private String [] m_aNsUri = new String [32];
  private int m_nNsCount;

  // The attributes of the current start tag, including namespace declarations
  private String [] m_aTagAttrName = new String [16];
  private String [] m_aTagAttrValue = new String [16];
  private int m_nTagAttrCount;
  // Only documents with an attribute order are checked for it, to keep the common path fast
  private boolean m_bAttributeOrder;
  private boolean m_bCharRefs;
  private String [] m_aTagAttrCharRefs = new String [16];

  /**
   * Constructor.
   *
   * @param aOS
   *        The stream to write to. It is not closed.
   */
  XmlPermDomWriter (@NonNull final OutputStream aOS)
  {
    m_aOS = aOS;
  }

  private void _flush () throws IOException
  {
    m_aOS.write (m_aBuf, 0, m_nBufLen);
    m_nBufLen = 0;
  }

  private void _writeByte (final int nByte) throws IOException
  {
    if (m_nBufLen == BUFFER_SIZE)
      _flush ();
    m_aBuf[m_nBufLen++] = (byte) nByte;
  }

  private void _writeBytes (final byte @NonNull [] aBytes, final int nOfs, final int nLen) throws IOException
  {
    if (nLen > BUFFER_SIZE - m_nBufLen)
    {
      _flush ();
      if (nLen > BUFFER_SIZE)
      {
        m_aOS.write (aBytes, nOfs, nLen);
        return;
      }
    }
    System.arraycopy (aBytes, nOfs, m_aBuf, m_nBufLen, nLen);
    m_nBufLen += nLen;
  }

  private void _writeBytes (final byte @NonNull [] aBytes) throws IOException
  {
    _writeBytes (aBytes, 0, aBytes.length);
  }

  private void _writeRaw (@NonNull final String sText) throws IOException
  {
    final byte [] aBytes = sText.getBytes (StandardCharsets.UTF_8);
    _writeBytes (aBytes, 0, aBytes.length);
  }

  /**
   * Write escaped text. The string is encoded at once, which is fast for the common ASCII and
   * Latin-1 strings; then runs of bytes that need no escaping are copied as a whole. Bytes of
   * multi-byte UTF-8 sequences are never ASCII, so the ASCII escapes cannot hit them.
   */
  /** Every character as character reference, decimal or hexadecimal */
  private void _writeCharRefs (@NonNull final String sText, @NonNull final String sMode) throws IOException
  {
    final boolean bHex = XmlPermCharRefs.MODE_HEX.equals (sMode);
    final StringBuilder aSB = new StringBuilder (sText.length () * 6);
    sText.codePoints ().forEach (c -> {
      aSB.append ("&#");
      if (bHex)
        aSB.append ('x').append (Integer.toHexString (c).toUpperCase (Locale.ROOT));
      else
        aSB.append (c);
      aSB.append (';');
    });
    _writeBytes (_ascii (aSB.toString ()));
  }

  private void _writeEscaped (@NonNull final String sText,
                              final byte @NonNull [] @NonNull [] aEscapes,
                              final boolean @NonNull [] aSafe) throws IOException
  {
    final byte [] aBytes = sText.getBytes (StandardCharsets.UTF_8);
    final int nLen = aBytes.length;
    int nRunStart = 0;
    int i = 0;
    while (true)
    {
      // Fast path: skip all bytes that are copied as they are
      while (i < nLen && aSafe[aBytes[i] & 0xff])
        i++;
      if (i == nLen)
        break;

      _writeBytes (aBytes, nRunStart, i - nRunStart);
      final int nByte = aBytes[i] & 0xff;
      if (nByte < 0x80)
      {
        _writeBytes (aEscapes[nByte]);
        i++;
      }
      else
        if (nByte == 0xc2)
        {
          final int nSecond = aBytes[i + 1] & 0xff;
          if (nSecond <= 0x9f)
          {
            // C1 control character U+0080 to U+009F
            _writeBytes (_ascii ("&#" + nSecond + ";"));
          }
          else
            _writeBytes (aBytes, i, 2);
          i += 2;
        }
        else
        {
          // Character outside the BMP
          final int nCodePoint = ((nByte & 0x07) << 18) |
                                 ((aBytes[i + 1] & 0x3f) << 12) |
                                 ((aBytes[i + 2] & 0x3f) << 6) |
                                 (aBytes[i + 3] & 0x3f);
          _writeBytes (_ascii ("&#" + nCodePoint + ";"));
          i += 4;
        }
      nRunStart = i;
    }
    _writeBytes (aBytes, nRunStart, nLen - nRunStart);
  }

  private String _lookupNamespaceUri (@NonNull final String sPrefix)
  {
    for (int i = m_nNsCount - 1; i >= 0; --i)
      if (m_aNsPrefix[i].equals (sPrefix))
        return m_aNsUri[i];
    return sPrefix.isEmpty () ? "" : null;
  }

  private int _getElementBindingIndex (@NonNull final String sPrefix, final int nNsMark)
  {
    for (int i = m_nNsCount - 1; i >= nNsMark; --i)
      if (m_aNsPrefix[i].equals (sPrefix))
        return i;
    return -1;
  }

  private void _addTagAttribute (@NonNull final String sName, @NonNull final String sValue)
  {
    if (m_nTagAttrCount == m_aTagAttrName.length)
    {
      m_aTagAttrName = Arrays.copyOf (m_aTagAttrName, m_nTagAttrCount * 2);
      m_aTagAttrValue = Arrays.copyOf (m_aTagAttrValue, m_nTagAttrCount * 2);
      m_aTagAttrCharRefs = Arrays.copyOf (m_aTagAttrCharRefs, m_nTagAttrCount * 2);
    }
    m_aTagAttrName[m_nTagAttrCount] = sName;
    m_aTagAttrValue[m_nTagAttrCount] = sValue;
    m_aTagAttrCharRefs[m_nTagAttrCount] = null;
    m_nTagAttrCount++;
  }

  private void _bind (@NonNull final String sPrefix, @NonNull final String sURI)
  {
    if (m_nNsCount == m_aNsPrefix.length)
    {
      m_aNsPrefix = Arrays.copyOf (m_aNsPrefix, m_nNsCount * 2);
      m_aNsUri = Arrays.copyOf (m_aNsUri, m_nNsCount * 2);
    }
    m_aNsPrefix[m_nNsCount] = sPrefix;
    m_aNsUri[m_nNsCount] = sURI;
    m_nNsCount++;
    _addTagAttribute (sPrefix.isEmpty () ? XMLConstants.XMLNS_ATTRIBUTE : XMLConstants.XMLNS_ATTRIBUTE + ':' + sPrefix,
                      sURI);
  }

  @NonNull
  private String _createPrefix (final int nNsMark)
  {
    int nIndex = 0;
    while (true)
    {
      final String ret = "ns" + nIndex;
      if (_lookupNamespaceUri (ret) == null && _getElementBindingIndex (ret, nNsMark) < 0)
        return ret;
      nIndex++;
    }
  }

  private boolean _isUsedByTagAttribute (@NonNull final String sPrefix)
  {
    // Attributes never use the default namespace
    if (sPrefix.isEmpty ())
      return false;
    final String sAttrPrefix = sPrefix + ':';
    for (int i = 0; i < m_nTagAttrCount; ++i)
      if (m_aTagAttrName[i].startsWith (sAttrPrefix))
        return true;
    return false;
  }

  /**
   * Make sure that a prefix is bound to a namespace URI at the current element.
   *
   * @return The prefix to use. It differs from the provided one only if an attribute of the
   *         element uses the provided one for another namespace.
   */
  @NonNull
  private String _ensureBinding (@NonNull final String sPrefix, @NonNull final String sURI, final int nNsMark)
  {
    if (XMLConstants.XML_NS_PREFIX.equals (sPrefix) || sURI.equals (_lookupNamespaceUri (sPrefix)))
      return sPrefix;

    if (_isUsedByTagAttribute (sPrefix))
    {
      final String sNewPrefix = _createPrefix (nNsMark);
      _bind (sNewPrefix, sURI);
      return sNewPrefix;
    }

    final int nIndex = _getElementBindingIndex (sPrefix, nNsMark);
    if (nIndex < 0)
      _bind (sPrefix, sURI);
    else
    {
      // Declared on this element for another namespace: change the declaration like the JDK does.
      // The children declare what they need themselves.
      final String sXmlns = sPrefix.isEmpty () ? XMLConstants.XMLNS_ATTRIBUTE
                                               : XMLConstants.XMLNS_ATTRIBUTE + ':' + sPrefix;
      m_aNsUri[nIndex] = sURI;
      for (int i = 0; i < m_nTagAttrCount; ++i)
        if (m_aTagAttrName[i].equals (sXmlns))
          m_aTagAttrValue[i] = sURI;
    }
    return sPrefix;
  }

  @NonNull
  private static String _getPrefix (@NonNull final String sQName)
  {
    final int nColon = sQName.indexOf (':');
    return nColon < 0 ? "" : sQName.substring (0, nColon);
  }

  @NonNull
  private static String _getWithPrefix (@NonNull final String sQName, @NonNull final String sPrefix)
  {
    final int nColon = sQName.indexOf (':');
    final String sLocalName = nColon < 0 ? sQName : sQName.substring (nColon + 1);
    return sPrefix.isEmpty () ? sLocalName : sPrefix + ':' + sLocalName;
  }

  private void _writeCdata (@NonNull final String sData) throws IOException
  {
    // The JDK omits empty CDATA sections
    if (!sData.isEmpty ())
    {
      _writeBytes (CDATA_START);
      _writeRaw (sData.replace ("]]>", "]]]]><![CDATA[>"));
      _writeBytes (CDATA_END);
    }
  }

  /**
   * @return <code>true</code> if a node from the provided one on writes something. Empty text
   *         nodes and empty CDATA sections write nothing, and like the JDK an element with only
   *         such children is written as empty element.
   */
  private static boolean _hasOutputChild (final Node aFirstChild)
  {
    for (Node aChild = aFirstChild; aChild != null; aChild = aChild.getNextSibling ())
    {
      final short nType = aChild.getNodeType ();
      if ((nType != Node.TEXT_NODE && nType != Node.CDATA_SECTION_NODE) || !aChild.getNodeValue ().isEmpty ())
        return true;
    }
    return false;
  }

  private void _writeElement (@NonNull final Element aElement) throws IOException
  {
    final int nNsMark = m_nNsCount;
    m_nTagAttrCount = 0;

    String sQName = aElement.getNodeName ();
    final String sElementPrefix = _getPrefix (sQName);
    final String sElementNs = aElement.getNamespaceURI ();
    if (sElementNs != null && aElement.getParentNode ().getNodeType () == Node.DOCUMENT_NODE)
      _ensureBinding (sElementPrefix, sElementNs, nNsMark);

    final NamedNodeMap aAttrs = aElement.getAttributes ();
    final int nAttrs = aAttrs.getLength ();
    // Namespace declarations first
    for (int i = 0; i < nAttrs; ++i)
    {
      final Attr aAttr = (Attr) aAttrs.item (i);
      if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aAttr.getNamespaceURI ()))
      {
        final String sName = aAttr.getNodeName ();
        final String sPrefix = sName.length () == XMLConstants.XMLNS_ATTRIBUTE.length () ? ""
                                                                                         : sName.substring (XMLConstants.XMLNS_ATTRIBUTE.length () +
                                                                                                            1);
        final String sURI = aAttr.getValue ();
        // Redundant declarations are dropped like the JDK does
        if (!sURI.equals (_lookupNamespaceUri (sPrefix)) && _getElementBindingIndex (sPrefix, nNsMark) < 0)
          _bind (sPrefix, sURI);
      }
    }

    // Then the other attributes, each with the declaration of its namespace if needed
    final int [] aOrder = m_bAttributeOrder ? XmlPermAttributeOrder.getOfElement (aElement) : null;
    for (int j = 0; j < nAttrs; ++j)
    {
      final Attr aAttr = (Attr) aAttrs.item (aOrder == null ? j : aOrder[j]);
      final String sNS = aAttr.getNamespaceURI ();
      if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (sNS))
        continue;

      String sName = aAttr.getNodeName ();
      if (sNS != null && !sNS.isEmpty ())
      {
        final String sPrefix = _getPrefix (sName);
        // An attribute without prefix has no namespace, so it needs one
        final String sRealPrefix = _ensureBinding (sPrefix.isEmpty () ? _createPrefix (nNsMark) : sPrefix,
                                                   sNS,
                                                   nNsMark);
        if (!sRealPrefix.equals (sPrefix))
          sName = _getWithPrefix (sName, sRealPrefix);
      }
      _addTagAttribute (sName, aAttr.getValue ());
      if (m_bCharRefs)
        m_aTagAttrCharRefs[m_nTagAttrCount - 1] = XmlPermCharRefs.getOfNode (aAttr);
    }

    // Finally the namespace of the element itself
    final String sRealPrefix = _ensureBinding (sElementPrefix, sElementNs == null ? "" : sElementNs, nNsMark);
    if (!sRealPrefix.equals (sElementPrefix))
      sQName = _getWithPrefix (sQName, sRealPrefix);

    _writeByte ('<');
    _writeRaw (sQName);
    for (int i = 0; i < m_nTagAttrCount; ++i)
    {
      _writeByte (' ');
      _writeRaw (m_aTagAttrName[i]);
      _writeBytes (ATTR_START);
      if (m_aTagAttrCharRefs[i] != null)
        _writeCharRefs (m_aTagAttrValue[i], m_aTagAttrCharRefs[i]);
      else
        _writeEscaped (m_aTagAttrValue[i], ATTR_ESCAPES, ATTR_SAFE);
      _writeByte ('"');
    }

    final Node aFirstChild = aElement.getFirstChild ();
    if (!_hasOutputChild (aFirstChild))
      _writeBytes (EMPTY_ELEMENT_END);
    else
    {
      _writeByte ('>');
      for (Node aChild = aFirstChild; aChild != null; aChild = aChild.getNextSibling ())
        _writeNodeRecursive (aChild);
      _writeBytes (END_TAG_START);
      _writeRaw (sQName);
      _writeByte ('>');
    }
    m_nNsCount = nNsMark;
  }

  private void _writeNodeRecursive (@NonNull final Node aNode) throws IOException
  {
    switch (aNode.getNodeType ())
    {
      case Node.ELEMENT_NODE:
        _writeElement ((Element) aNode);
        break;
      case Node.TEXT_NODE:
      {
        final String sCharRefs = m_bCharRefs ? XmlPermCharRefs.getOfNode (aNode) : null;
        if (sCharRefs != null)
          _writeCharRefs (aNode.getNodeValue (), sCharRefs);
        else
          _writeEscaped (aNode.getNodeValue (), TEXT_ESCAPES, TEXT_SAFE);
        break;
      }
      case Node.CDATA_SECTION_NODE:
        _writeCdata (aNode.getNodeValue ());
        break;
      case Node.COMMENT_NODE:
        _writeBytes (COMMENT_START);
        _writeRaw (aNode.getNodeValue ());
        _writeBytes (COMMENT_END);
        break;
      case Node.PROCESSING_INSTRUCTION_NODE:
      {
        _writeBytes (PI_START);
        _writeRaw (aNode.getNodeName ());
        final String sData = aNode.getNodeValue ();
        if (sData != null && !sData.isEmpty ())
        {
          _writeByte (' ');
          _writeRaw (sData);
        }
        _writeBytes (PI_END);
        break;
      }
      default:
        // Document types and entity references do not occur, as DOCTYPE is not allowed
        break;
    }
  }

  /**
   * Write a document: the XML declaration, then each top-level node on its own line, because the
   * DOM does not keep whitespace outside the document element.
   *
   * @param aDoc
   *        The document to write. May not be <code>null</code>.
   * @throws IOException
   *         if writing fails
   */
  void write (@NonNull final Document aDoc) throws IOException
  {
    m_bAttributeOrder = XmlPermAttributeOrder.isUsed (aDoc);
    m_bCharRefs = XmlPermCharRefs.isUsed (aDoc);
    _writeBytes (XML_DECLARATION);
    for (Node aChild = aDoc.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild.getNodeType () != Node.DOCUMENT_TYPE_NODE)
      {
        _writeNodeRecursive (aChild);
        _writeByte ('\n');
      }
    _flush ();
    m_aOS.flush ();
  }
}

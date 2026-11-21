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
package com.helger.xmlperm.core.mutator;

import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Attr;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.charset.EUnicodeBOM;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.core.XMLPermEncoding;

/**
 * Mutator <code>encoding</code>: writes the whole document in another character encoding - UTF-16
 * (with byte order mark), UTF-16LE (without), UTF-8 with byte order mark, ISO-8859-1 and US-ASCII
 * (other characters as character references), and UTF-8 bytes declared as ISO-8859-1. The target
 * must be the root element. An encoding that cannot represent a character in a name, comment,
 * processing instruction or CDATA section (where no character reference is possible) is skipped
 * with a warning. The content stays the same, except for the wrong declaration.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class EncodingMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "encoding";

  private static final String PARAM_ENCODINGS = "encodings";

  private static final String ENC_UTF16 = "utf-16";
  private static final String ENC_UTF16LE = "utf-16le";
  private static final String ENC_UTF8_BOM = "utf-8-bom";
  private static final String ENC_ISO_8859_1 = "iso-8859-1";
  private static final String ENC_US_ASCII = "us-ascii";
  private static final String ENC_WRONG_DECLARATION = "wrong-declaration";
  private static final ICommonsList <String> ALL_ENCODINGS = new CommonsArrayList <> (ENC_UTF16,
                                                                                     ENC_UTF16LE,
                                                                                     ENC_UTF8_BOM,
                                                                                     ENC_ISO_8859_1,
                                                                                     ENC_US_ASCII,
                                                                                     ENC_WRONG_DECLARATION);

  /**
   * Constructor
   */
  public EncodingMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Writes the document in another character encoding",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_ENCODINGS,
                                                                     "Comma separated encodings: utf-16, utf-16le, utf-8-bom, iso-8859-1, us-ascii, wrong-declaration (default: all)")));
  }

  private static boolean _canEncode (@NonNull final CharsetEncoder aEncoder, @NonNull final String s)
  {
    return aEncoder.canEncode (s);
  }

  /**
   * @return <code>true</code> if all characters that cannot be written as character references
   *         (names, comments, processing instructions, CDATA sections) can be encoded.
   */
  private static boolean _canEncodeMarkupRecursive (@NonNull final Node aNode, @NonNull final CharsetEncoder aEncoder)
  {
    switch (aNode.getNodeType ())
    {
      case Node.ELEMENT_NODE:
      {
        if (!_canEncode (aEncoder, aNode.getNodeName ()))
          return false;
        final NamedNodeMap aAttrs = aNode.getAttributes ();
        for (int i = 0; i < aAttrs.getLength (); ++i)
          if (!_canEncode (aEncoder, ((Attr) aAttrs.item (i)).getName ()))
            return false;
        break;
      }
      case Node.COMMENT_NODE:
      case Node.CDATA_SECTION_NODE:
      case Node.PROCESSING_INSTRUCTION_NODE:
        if (!_canEncode (aEncoder, aNode.getNodeName ()) || !_canEncode (aEncoder, aNode.getNodeValue ()))
          return false;
        break;
      default:
        break;
    }
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (!_canEncodeMarkupRecursive (aChild, aEncoder))
        return false;
    return true;
  }

  private static boolean _hasNonASCIIRecursive (@NonNull final Node aNode)
  {
    final String sValue = aNode.getNodeValue ();
    if (sValue != null && !StandardCharsets.US_ASCII.newEncoder ().canEncode (sValue))
      return true;
    if (!StandardCharsets.US_ASCII.newEncoder ().canEncode (aNode.getNodeName ()))
      return true;
    final NamedNodeMap aAttrs = aNode.getAttributes ();
    if (aAttrs != null)
      for (int i = 0; i < aAttrs.getLength (); ++i)
        if (_hasNonASCIIRecursive (aAttrs.item (i)))
          return true;
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (_hasNonASCIIRecursive (aChild))
        return true;
    return false;
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (!isRootElement (aTarget))
    {
      aCtx.error ("The mutator '" + NAME + "' changes the whole document and requires the root element as target");
      return ret;
    }
    final ICommonsList <String> aEncodings = getKeywords (aCtx, PARAM_ENCODINGS, ALL_ENCODINGS, ALL_ENCODINGS);
    if (aEncodings == null)
      return ret;

    final Node aRoot = aTarget.getNode ();
    for (final String sEncoding : aEncodings)
    {
      final XMLPermEncoding aEncoding = switch (sEncoding)
      {
        case ENC_UTF16 -> new XMLPermEncoding (StandardCharsets.UTF_16BE, "UTF-16", EUnicodeBOM.BOM_UTF_16_BIG_ENDIAN);
        case ENC_UTF16LE -> new XMLPermEncoding (StandardCharsets.UTF_16LE, "UTF-16LE", null);
        case ENC_UTF8_BOM -> new XMLPermEncoding (StandardCharsets.UTF_8, "UTF-8", EUnicodeBOM.BOM_UTF_8);
        case ENC_ISO_8859_1 -> new XMLPermEncoding (StandardCharsets.ISO_8859_1, "ISO-8859-1", null);
        case ENC_US_ASCII -> new XMLPermEncoding (StandardCharsets.US_ASCII, "US-ASCII", null);
        default -> new XMLPermEncoding (StandardCharsets.UTF_8, "ISO-8859-1", null);
      };
      final Charset aCharset = aEncoding.charset ();
      if (!_canEncodeMarkupRecursive (aRoot, aCharset.newEncoder ()))
      {
        aCtx.warn ("The encoding '" + sEncoding + "' cannot represent all characters of names, comments, processing instructions and CDATA sections and is skipped");
        continue;
      }
      if (ENC_WRONG_DECLARATION.equals (sEncoding) && !_hasNonASCIIRecursive (aRoot))
      {
        // Without non-ASCII characters the wrong declaration makes no difference
        continue;
      }
      ret.add (IMutationVariant.of ("encoding " + sEncoding, t -> aEncoding.setOnDocument (t.getNode ().getOwnerDocument ())));
    }
    return ret;
  }
}

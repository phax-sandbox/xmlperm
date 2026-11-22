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

import java.util.Objects;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.base.string.XmlWhitespace;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaTypeInfo;
import com.helger.xmlperm.core.XmlPermDomHelper;

/**
 * Mutator <code>id-ref</code>: breaks the identity constraints of <code>xs:ID</code> and
 * <code>xs:IDREF</code> values. For an ID: the value of another attribute or element of the same
 * name in the document (a duplicate ID); for an IDREF: a value that is no ID of the document (a
 * dangling reference); for both: values that are no NCName. The kind comes from the key
 * <code>kind</code> or the schema type; only then the values are known to be invalid.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class IdRefMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "id-ref";

  /** The value of a dangling reference */
  public static final String DANGLING_REFERENCE = "xmlperm-missing-id";

  /** The key <code>kind</code> */
  public static final String PARAM_KIND = "kind";

  /** The value <code>id</code> */
  public static final String KIND_ID = "id";
  /** The value <code>idref</code> */
  public static final String KIND_IDREF = "idref";

  /**
   * Constructor
   */
  public IdRefMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Creates duplicate IDs, dangling ID references and values that are no NCName",
           new CommonsArrayList <> (MutatorParam.optional (PARAM_KIND,
                                                           "id or idref (default: from the schema type, else both)")));
  }

  private static void _collectSameNamedValuesRecursive (@NonNull final Node aNode,
                                                        @NonNull final IMutationTarget aTarget,
                                                        @NonNull final ICommonsList <String> aTargetList)
  {
    if (aNode instanceof final Element aElement)
    {
      if (aTarget.getType () == EMutationTargetType.ATTRIBUTE)
      {
        final NamedNodeMap aAttrs = aElement.getAttributes ();
        for (int i = 0; i < aAttrs.getLength (); ++i)
        {
          final Attr aAttr = (Attr) aAttrs.item (i);
          if (aAttr != aTarget.getNode () &&
              Objects.equals (aAttr.getNamespaceURI (), aTarget.getAttributeNamespaceUri ()) &&
              Objects.equals (aAttr.getLocalName (), aTarget.getNode ().getLocalName ()))
            aTargetList.add (aAttr.getValue ());
        }
      }
      else
        if (aElement != aTarget.getNode () &&
            !XmlPermDomHelper.hasChildElements (aElement) &&
            Objects.equals (aElement.getNamespaceURI (), aTarget.getNode ().getNamespaceURI ()) &&
            Objects.equals (aElement.getLocalName (), aTarget.getNode ().getLocalName ()))
          aTargetList.add (aElement.getTextContent ());
    }
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      _collectSameNamedValuesRecursive (aChild, aTarget, aTargetList);
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    if (aTarget.getType () != EMutationTargetType.ATTRIBUTE && aTarget.getType () != EMutationTargetType.ELEMENT)
    {
      aCtx.error ("The mutator '" + NAME + "' requires an attribute or an element");
      return null;
    }
    String sKind = null;
    if (aCtx.getParameters ().has (PARAM_KIND))
    {
      sKind = aCtx.getParameters ().getFirst (PARAM_KIND);
      if (!KIND_ID.equals (sKind) && !KIND_IDREF.equals (sKind))
      {
        aCtx.error ("Invalid value '" + sKind + "' of key '" + PARAM_KIND + "'. Allowed are '" + KIND_ID + "' and '" + KIND_IDREF + "'");
        return null;
      }
    }
    else
    {
      final SchemaTypeInfo aSchema = aCtx.getSchemaTypeInfo (aTarget);
      if (aSchema != null)
      {
        if ("ID".equals (aSchema.builtinType ()))
          sKind = KIND_ID;
        else
          if ("IDREF".equals (aSchema.builtinType ()))
            sKind = KIND_IDREF;
          else
            aCtx.warn ("The schema type '" + aSchema.typeName () + "' of " + aTarget.getDisplayName () +
                       " is neither xs:ID nor xs:IDREF, so no value is known to be invalid");
      }
    }
    final boolean bKnown = sKind != null;

    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    if (sKind == null || KIND_ID.equals (sKind))
    {
      final ICommonsList <String> aOthers = new CommonsArrayList <> ();
      final Document aDoc = aTarget.getNode ().getOwnerDocument ();
      _collectSameNamedValuesRecursive (aDoc, aTarget, aOthers);
      final String sCurrent = XmlWhitespace.collapseXmlWhitespace (sCurrentValue);
      final String sDuplicate = aOthers.findFirst (x -> !x.isEmpty () && !XmlWhitespace.collapseXmlWhitespace (x).equals (sCurrent));
      if (sDuplicate != null)
        ret.add (new NewValue ("duplicate ID '" + getDisplayValue (sDuplicate) + "'", sDuplicate, bKnown));
    }
    if (sKind == null || KIND_IDREF.equals (sKind))
      ret.add (new NewValue ("dangling reference", DANGLING_REFERENCE, bKnown));
    for (final String sInvalid : new String [] { "1abc", "a b", "a:b", "" })
      ret.add (new NewValue ("no NCName '" + sInvalid + "'", sInvalid, bKnown));
    return ret;
  }
}

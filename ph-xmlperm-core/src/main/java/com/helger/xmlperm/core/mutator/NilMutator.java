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

import java.util.EnumSet;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.core.XMLPermDOMHelper;

/**
 * Mutator <code>nil</code>: adds <code>xsi:nil</code> to the target element - <code>true</code>
 * with the content removed, <code>true</code> with the content kept (always invalid, a nilled
 * element must be empty) and <code>false</code>. Whether the element is nillable comes from the key
 * <code>nillable</code> or the schema; for a non-nillable element every variant is known to be
 * invalid, for a nillable one with a fixed value the nilled empty element too.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class NilMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "nil";

  private static final String PARAM_NILLABLE = "nillable";

  private static final String ATTR_NIL = "nil";
  private static final String DEFAULT_PREFIX = "xsi";

  /**
   * Constructor
   */
  public NilMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Adds xsi:nil to the target element: true without content, true with content, false",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.optional (PARAM_NILLABLE,
                                                           "'true' or 'false' if the element is nillable (default: from the schema, else unknown)")));
  }

  private static void _setNil (@NonNull final Element aElement, @NonNull final String sValue, final boolean bRemoveContent)
  {
    if (bRemoveContent)
      while (aElement.getFirstChild () != null)
        aElement.removeChild (aElement.getFirstChild ());

    // Use a prefix in scope for the XSI namespace, else declare one
    String sPrefix = aElement.lookupPrefix (XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI);
    if (sPrefix == null)
    {
      sPrefix = DEFAULT_PREFIX;
      int nIndex = 1;
      while (aElement.lookupNamespaceURI (sPrefix) != null)
        sPrefix = DEFAULT_PREFIX + nIndex++;
      aElement.setAttributeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI,
                               XMLConstants.XMLNS_ATTRIBUTE + ":" + sPrefix,
                               XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI);
    }
    aElement.setAttributeNS (XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI, sPrefix + ":" + ATTR_NIL, sValue);
  }

  private static boolean _hasContent (@NonNull final Element aElement)
  {
    for (Node aChild = aElement.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild.getNodeType () == Node.ELEMENT_NODE ||
          aChild.getNodeType () == Node.CDATA_SECTION_NODE ||
          aChild.getNodeType () == Node.TEXT_NODE && !XMLPermDOMHelper.isWhitespaceText (aChild))
        return true;
    return false;
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final Boolean aNillableParam = aCtx.getParameters ().has (PARAM_NILLABLE) ? getBoolean (aCtx, PARAM_NILLABLE, false)
                                                                              : null;
    if (aCtx.getParameters ().has (PARAM_NILLABLE) && aNillableParam == null)
      return ret;

    Boolean aNillable = aNillableParam;
    boolean bHasFixed = false;
    final SchemaElementInfo aSchema = aCtx.getSchemaElementInfo (aTarget);
    if (aSchema != null)
    {
      if (aNillable == null)
        aNillable = Boolean.valueOf (aSchema.nillable ());
      bHasFixed = aSchema.fixedValue () != null;
    }
    final boolean bNotNillable = aNillable != null && !aNillable.booleanValue ();

    final Element aElement = (Element) aTarget.getNode ();
    ret.add (IMutationVariant.of ("nil", bNotNillable || bHasFixed, t -> _setNil ((Element) t.getNode (), "true", true)));
    // A nilled element must be empty, whether nillable or not
    if (_hasContent (aElement))
      ret.add (IMutationVariant.of ("nil with content", true, t -> _setNil ((Element) t.getNode (), "true", false)));
    ret.add (IMutationVariant.of ("nil false", bNotNillable, t -> _setNil ((Element) t.getNode (), "false", false)));
    return ret;
  }
}

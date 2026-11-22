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

import javax.xml.namespace.QName;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Attr;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaAttributeInfo;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.core.XmlPermDomHelper;

/**
 * Mutator <code>fixed-default</code>: works with the fixed and default value constraints of an
 * attribute or of the content of an element. For a fixed value: the fixed value, another value
 * (known to be invalid) and the value left out; for a default value: the default value and the
 * value left out (so that the default applies). The constraints come from the keys
 * <code>fixed</code> and <code>default</code> or from the schema. The attribute does not need to be
 * present.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class FixedDefaultMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "fixed-default";

  /** The key <code>fixed</code> */
  public static final String PARAM_FIXED = "fixed";
  /** The key <code>default</code> */
  public static final String PARAM_DEFAULT = "default";

  /**
   * Constructor
   */
  public FixedDefaultMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Sets, changes and leaves out values with a fixed or default value constraint",
           EnumSet.of (EMutationTargetType.ELEMENT, EMutationTargetType.ATTRIBUTE),
           new CommonsArrayList <> (MutatorParam.optional (PARAM_FIXED, "The fixed value (default: from the schema)"),
                                    MutatorParam.optional (PARAM_DEFAULT, "The default value (default: from the schema)")));
  }

  @Override
  public boolean isSupportingAbsentAttribute ()
  {
    return true;
  }

  private static void _setValue (@NonNull final IMutationTarget aTarget, @NonNull final String sValue)
  {
    if (aTarget.getType () == EMutationTargetType.ATTRIBUTE && !aTarget.exists ())
      aTarget.getOwnerElement ().setAttributeNS (aTarget.getAttributeNamespaceUri (), aTarget.getAttributeQName (), sValue);
    else
      XmlPermDomHelper.setCharacterContent (aTarget, sValue);
  }

  private static void _leaveOut (@NonNull final IMutationTarget aTarget)
  {
    if (aTarget.getType () == EMutationTargetType.ATTRIBUTE)
    {
      if (aTarget.exists ())
        aTarget.getOwnerElement ().removeAttributeNode ((Attr) aTarget.getNode ());
    }
    else
      XmlPermDomHelper.setCharacterContent (aTarget, "");
  }

  @NonNull
  private static String _getLocalName (@NonNull final String sQName)
  {
    final int nColon = sQName.indexOf (':');
    return nColon < 0 ? sQName : sQName.substring (nColon + 1);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final boolean bAttribute = aTarget.getType () == EMutationTargetType.ATTRIBUTE;
    if (!bAttribute && XmlPermDomHelper.hasChildElements (aTarget.getNode ()))
    {
      aCtx.error ("The mutator '" + NAME + "' requires an element without child elements, but " +
                  aTarget.getDisplayName () +
                  " has child elements");
      return ret;
    }

    // Parameters win, the schema provides what they leave open
    String sFixed = aCtx.getParameters ().getFirst (PARAM_FIXED);
    String sDefault = aCtx.getParameters ().getFirst (PARAM_DEFAULT);
    final SchemaElementInfo aSchema = aCtx.getSchemaElementInfo (aTarget);
    if (aSchema != null && sFixed == null && sDefault == null)
    {
      if (bAttribute)
      {
        final String sNamespaceUri = aTarget.getAttributeNamespaceUri ();
        final SchemaAttributeInfo aAttr = aSchema.getAttribute (new QName (sNamespaceUri == null ? "" : sNamespaceUri,
                                                                           _getLocalName (aTarget.getAttributeQName ())));
        if (aAttr != null)
        {
          sFixed = aAttr.fixedValue ();
          sDefault = aAttr.defaultValue ();
        }
      }
      else
      {
        sFixed = aSchema.fixedValue ();
        sDefault = aSchema.defaultValue ();
      }
    }
    if (sFixed == null && sDefault == null)
    {
      aCtx.error ("The key '" + PARAM_FIXED + "' or '" + PARAM_DEFAULT +
                  "', or a schema with a fixed or default value for " +
                  aTarget.getDisplayName () +
                  ", is required");
      return ret;
    }

    final String sCurrent = aTarget.exists () ? XmlPermDomHelper.getCharacterContent (aTarget) : null;
    final String sConstraint = sFixed != null ? sFixed : sDefault;
    final String sKind = sFixed != null ? "fixed" : "default";
    if (!sConstraint.equals (sCurrent))
      ret.add (IMutationVariant.of (sKind + " value", t -> _setValue (t, sConstraint)));
    if (sFixed != null)
    {
      final String sOther = "X" + sFixed;
      ret.add (IMutationVariant.of ("other than fixed value", true, t -> _setValue (t, sOther)));
    }
    // Left out, the constraint applies
    if (aTarget.exists () && (!bAttribute || sCurrent != null))
      ret.add (IMutationVariant.of (bAttribute ? "attribute left out" : "empty content", t -> _leaveOut (t)));
    return ret;
  }
}

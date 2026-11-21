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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.base.string.XmlWhitespace;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsSet;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaTypeInfo;

/**
 * Mutator <code>boolean</code>: replaces <code>xs:boolean</code> character content with the other
 * spelling of the same value (<code>lexical</code>: <code>true</code>/<code>1</code>,
 * <code>false</code>/<code>0</code>), the opposite value in the same spelling
 * (<code>negated</code>) and values that are no <code>xs:boolean</code> (<code>invalid</code>).
 * Using this mutator states that the content is an <code>xs:boolean</code>, so the invalid values
 * are known to be invalid - unless the schema type of the target is not boolean, which is reported
 * as a warning.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class BooleanMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "boolean";

  private static final String PARAM_MODE = "mode";

  private static final String MODE_LEXICAL = "lexical";
  private static final String MODE_NEGATED = "negated";
  private static final String MODE_INVALID = "invalid";
  private static final ICommonsList <String> ALL_MODES = new CommonsArrayList <> (MODE_LEXICAL, MODE_NEGATED, MODE_INVALID);

  private static final String SCHEMA_TYPE_BOOLEAN = "boolean";

  /**
   * Constructor
   */
  public BooleanMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces boolean character content with other spellings, the negated value and invalid values",
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_MODE,
                                                                     "Comma separated variant kinds: lexical, negated, invalid (default: all)")));
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final ICommonsList <String> aModes = getKeywords (aCtx, PARAM_MODE, ALL_MODES, ALL_MODES);
    if (aModes == null)
      return null;

    boolean bKnown = true;
    final SchemaTypeInfo aSchema = aCtx.getSchemaTypeInfo (aTarget);
    if (aSchema != null && !SCHEMA_TYPE_BOOLEAN.equals (aSchema.builtinType ()))
    {
      aCtx.warn ("The schema type '" + aSchema.typeName () + "' of " + aTarget.getDisplayName () +
                 " is not boolean (it is based on 'xs:" + aSchema.builtinType () + "'), so no value is known to be invalid");
      bKnown = false;
    }

    // xs:boolean collapses whitespace
    final String sValue = XmlWhitespace.collapseXmlWhitespace (sCurrentValue);
    final boolean bTrue = "true".equals (sValue) || "1".equals (sValue);
    final boolean bFalse = "false".equals (sValue) || "0".equals (sValue);
    if (!bTrue && !bFalse && (aModes.contains (MODE_LEXICAL) || aModes.contains (MODE_NEGATED)))
    {
      aCtx.error ("The current value '" + getDisplayValue (sCurrentValue) + "' of " + aTarget.getDisplayName () +
                  " is not an xs:boolean. Only the mode '" + MODE_INVALID + "' can be used");
      return null;
    }
    final boolean bNumeric = "1".equals (sValue) || "0".equals (sValue);

    final ICommonsList <NewValue> aAll = new CommonsArrayList <> ();
    for (final String sMode : aModes)
      switch (sMode)
      {
        case MODE_LEXICAL -> aAll.add (new NewValue ("other spelling",
                                                     bNumeric ? bTrue ? "true" : "false" : bTrue ? "1" : "0"));
        case MODE_NEGATED -> aAll.add (new NewValue ("negated",
                                                     bNumeric ? bTrue ? "0" : "1" : bTrue ? "false" : "true"));
        case MODE_INVALID -> {
          for (final String sInvalid : new String [] { "TRUE",
                                                       "True",
                                                       "FALSE",
                                                       "yes",
                                                       "no",
                                                       "on",
                                                       "off",
                                                       "t",
                                                       "f",
                                                       "01",
                                                       "2",
                                                       "-1",
                                                       "true false",
                                                       "" })
            aAll.add (new NewValue ("invalid '" + sInvalid + "'", sInvalid, bKnown));
        }
        default -> throw new IllegalStateException ("Unexpected mode '" + sMode + "'");
      }

    final ICommonsSet <String> aSeen = new CommonsHashSet <> ();
    aSeen.add (sCurrentValue);
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final NewValue aNewValue : aAll)
      if (aSeen.add (aNewValue.value ()))
        ret.add (aNewValue);
    return ret;
  }
}

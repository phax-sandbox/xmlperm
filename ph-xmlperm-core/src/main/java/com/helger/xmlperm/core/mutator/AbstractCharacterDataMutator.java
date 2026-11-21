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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.core.XMLPermDOMHelper;

/**
 * Abstract base class for mutators that replace the character content of a target: the text
 * content of an element without child elements, the value of an attribute, or the data of a text
 * node, CDATA section or comment. Subclasses only compute the new values from the current one.
 *
 * @author Philip Helger
 */
public abstract class AbstractCharacterDataMutator extends AbstractMutator
{
  /**
   * A new value with the name of the variant that creates it.
   *
   * @param name
   *        The variant name. Never <code>null</code> nor empty.
   * @param value
   *        The new character content. Never <code>null</code>.
   * @param knownInvalid
   *        <code>true</code> if the value is known to violate a stated constraint, see
   *        {@link IMutationVariant#isKnownInvalid()}.
   */
  protected record NewValue (@NonNull @Nonempty String name, @NonNull String value, boolean knownInvalid)
  {
    /**
     * Constructor for a value without known validity.
     *
     * @param name
     *        The variant name. Never <code>null</code> nor empty.
     * @param value
     *        The new character content. Never <code>null</code>.
     */
    public NewValue (@NonNull @Nonempty final String name, @NonNull final String value)
    {
      this (name, value, false);
    }
  }

  /** All target types with character content */
  protected static final EnumSet <EMutationTargetType> CHARACTER_DATA_TYPES = EnumSet.allOf (EMutationTargetType.class);

  /**
   * Constructor
   *
   * @param sName
   *        The mutator name. May neither be <code>null</code> nor empty.
   * @param aAliases
   *        The aliases. May not be <code>null</code>.
   * @param sDescription
   *        The description. May neither be <code>null</code> nor empty.
   * @param aParams
   *        The mutator specific parameters. May not be <code>null</code>.
   */
  protected AbstractCharacterDataMutator (@NonNull @Nonempty final String sName,
                                          @NonNull final ICommonsList <String> aAliases,
                                          @NonNull @Nonempty final String sDescription,
                                          @NonNull final ICommonsList <MutatorParam> aParams)
  {
    super (sName, aAliases, sDescription, CHARACTER_DATA_TYPES, aParams);
  }

  /**
   * Compute the new values for a target.
   *
   * @param aCtx
   *        The mutation context. May not be <code>null</code>.
   * @param aTarget
   *        The target in the original document. May not be <code>null</code>.
   * @param sCurrentValue
   *        The current character content. May not be <code>null</code>.
   * @return The new values in variant order, or <code>null</code> if an error was reported.
   */
  @Nullable
  protected abstract ICommonsList <NewValue> getNewValues (@NonNull IMutationContext aCtx,
                                                           @NonNull IMutationTarget aTarget,
                                                           @NonNull String sCurrentValue);

  @NonNull
  @ReturnsMutableCopy
  public final ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                               @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (aTarget.getType () == EMutationTargetType.ELEMENT && XMLPermDOMHelper.hasChildElements (aTarget.getNode ()))
    {
      aCtx.error ("The mutator '" + getName () + "' requires an element without child elements, but " +
                  aTarget.getDisplayName () +
                  " has child elements");
      return ret;
    }

    final ICommonsList <NewValue> aValues = getNewValues (aCtx, aTarget, XMLPermDOMHelper.getCharacterContent (aTarget));
    if (aValues != null)
      for (final NewValue aValue : aValues)
      {
        final String sError = XMLPermDOMHelper.getCharacterContentError (aTarget.getType (), aValue.value ());
        if (sError != null)
        {
          aCtx.error ("The value '" + getDisplayValue (aValue.value ()) + "' cannot be used: " + sError);
          return ret;
        }
        final String sNewValue = aValue.value ();
        ret.add (IMutationVariant.of (aValue.name (),
                                      aValue.knownInvalid (),
                                      t -> XMLPermDOMHelper.setCharacterContent (t, sNewValue)));
      }
    return ret;
  }
}

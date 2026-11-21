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

import java.text.Normalizer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsSet;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;

/**
 * Mutator <code>unicode-normalization</code>: replaces the character content with its Unicode
 * normalisation forms NFC, NFD, NFKC and NFKD, where they differ from the current content (e.g.
 * <code>é</code> as one character and as <code>e</code> plus combining accent). It tests
 * consumers that compare strings, e.g. against code lists.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class UnicodeNormalizationMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "unicode-normalization";

  /**
   * Constructor
   */
  public UnicodeNormalizationMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces the character content with its Unicode normalisation forms NFC, NFD, NFKC and NFKD",
           new CommonsArrayList <> ());
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final ICommonsSet <String> aSeen = new CommonsHashSet <> ();
    aSeen.add (sCurrentValue);
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final Normalizer.Form eForm : Normalizer.Form.values ())
    {
      final String sValue = Normalizer.normalize (sCurrentValue, eForm);
      if (aSeen.add (sValue))
        ret.add (new NewValue (eForm.name (), sValue));
    }
    if (ret.isEmpty ())
      aCtx.warn ("All normalisation forms of the content of " + aTarget.getDisplayName () + " are equal to it");
    return ret;
  }
}

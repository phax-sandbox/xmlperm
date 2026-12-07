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
package com.helger.xmlperm.schematron.coverage;

import org.jspecify.annotations.NonNull;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsOrderedSet;

/**
 * One document created by {@link XmlPermSchematronMutantGenerator}. It is schema-valid.
 *
 * @param filename
 *        The suggested file name (see {@link com.helger.xmlperm.core.MutationResult#getSuggestedFilename(String)}).
 * @param bytes
 *        The serialised document. Not copied; must not be modified.
 * @param schematronRuleIDsToFire
 *        The IDs of the Schematron rules the document makes fire (confirmed by the Schematron coverage).
 *        Empty for documents that only change values within their schema types.
 * @author Philip Helger
 */
public record XmlPermMutant (@NonNull String filename,
                             byte @NonNull [] bytes,
                             @NonNull ICommonsOrderedSet <String> schematronRuleIDsToFire)
{
  public XmlPermMutant
  {
    ValueEnforcer.notEmpty (filename, "Filename");
    ValueEnforcer.notNull (bytes, "Bytes");
    ValueEnforcer.notNull (schematronRuleIDsToFire, "SchematronRuleIDsToFire");
    schematronRuleIDsToFire = new CommonsLinkedHashSet <> (schematronRuleIDsToFire);
  }

  /**
   * @return <code>true</code> if the document makes at least one Schematron rule fire.
   */
  public boolean isFailing ()
  {
    return schematronRuleIDsToFire.isNotEmpty ();
  }
}

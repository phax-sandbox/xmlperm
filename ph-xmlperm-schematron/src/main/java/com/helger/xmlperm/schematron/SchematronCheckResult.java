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
package com.helger.xmlperm.schematron;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedSet;

/**
 * The Schematron validation of a document, compared with its expectations.
 *
 * @param toFire
 *        The IDs of the rules that must fire (<code>schematron-invalid</code>), or with
 *        <code>unchanged</code> the keys ({@link SchematronFiredRule#getKey()}) of the rules that
 *        fire for the document without mutations.
 * @param notToFire
 *        The IDs of the rules that must not fire (<code>schematron-valid</code>).
 * @param unchanged
 *        <code>true</code> if no rule other than those of <code>toFire</code> may fire
 *        (<code>schematron-unchanged</code>).
 * @param fired
 *        The rules that fired, of all Schematrons, in order.
 * @param error
 *        The error text if the validation itself failed (no verdict), else <code>null</code>.
 * @author Philip Helger
 */
public record SchematronCheckResult (@NonNull ICommonsOrderedSet <String> toFire,
                                     @NonNull ICommonsOrderedSet <String> notToFire,
                                     boolean unchanged,
                                     @NonNull ICommonsList <SchematronFiredRule> fired,
                                     @Nullable String error)
{
  /**
   * @return The IDs of the fired rules that have one. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsOrderedSet <String> getFiredRuleIDs ()
  {
    final ICommonsOrderedSet <String> ret = new CommonsLinkedHashSet <> ();
    for (final SchematronFiredRule aRule : fired)
      if (aRule.id () != null)
        ret.add (aRule.id ());
    return ret;
  }

  @NonNull
  private ICommonsOrderedSet <String> _getFiredRuleKeys ()
  {
    final ICommonsOrderedSet <String> ret = new CommonsLinkedHashSet <> ();
    for (final SchematronFiredRule aRule : fired)
      ret.add (aRule.getKey ());
    return ret;
  }

  /**
   * @return <code>true</code> if the document has Schematron expectations.
   */
  public boolean hasExpectation ()
  {
    return unchanged || toFire.isNotEmpty () || notToFire.isNotEmpty ();
  }

  /**
   * @return The expected rules that did not fire. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsOrderedSet <String> getMissingRuleIDs ()
  {
    final ICommonsOrderedSet <String> aFired = _getFiredRuleKeys ();
    final ICommonsOrderedSet <String> ret = new CommonsLinkedHashSet <> ();
    for (final String sID : toFire)
      if (!aFired.contains (sID))
        ret.add (sID);
    return ret;
  }

  /**
   * @return The rules that fired although they must not: those of <code>notToFire</code>, and with
   *         <code>unchanged</code> all that are not in <code>toFire</code>. Never
   *         <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsOrderedSet <String> getUnexpectedRuleIDs ()
  {
    final ICommonsOrderedSet <String> aFired = _getFiredRuleKeys ();
    final ICommonsOrderedSet <String> ret = new CommonsLinkedHashSet <> ();
    for (final String sID : notToFire)
      if (aFired.contains (sID))
        ret.add (sID);
    if (unchanged)
      for (final String sKey : aFired)
        if (!toFire.contains (sKey))
          ret.add (sKey);
    return ret;
  }

  /**
   * @return <code>true</code> if the Schematron could be applied, all rules that must fire fired and
   *         none of the rules that must not fire fired. A Schematron that cannot be applied (e.g. a
   *         dynamic XPath error) never meets the expectation, also without declared expectations.
   */
  public boolean isExpectationMet ()
  {
    return error == null && getMissingRuleIDs ().isEmpty () && getUnexpectedRuleIDs ().isEmpty ();
  }
}

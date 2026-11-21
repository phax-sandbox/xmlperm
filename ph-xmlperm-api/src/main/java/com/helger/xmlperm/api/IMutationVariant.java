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
package com.helger.xmlperm.api;

import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.base.enforce.ValueEnforcer;

/**
 * A single variant created by a mutator for a single target. Applying the variant to the
 * equivalent target in a copy of the original document creates one mutated document.
 * <p>
 * A variant is created from the original document, but applied to a copy of it. Implementations
 * must therefore never keep references to nodes of the original document. Everything a variant
 * needs is either computed up front (e.g. a value or a permutation of child indices) or taken from
 * the target passed to {@link #apply(IMutationTarget)}.
 *
 * @author Philip Helger
 */
public interface IMutationVariant
{
  /**
   * @return A short, human readable description of this variant, like <code>value 01</code> or
   *         <code>move first</code>. It is used in reports and manifests and should be unique
   *         within the variants of one target. Never <code>null</code>.
   */
  @NonNull
  @Nonempty
  String getName ();

  /**
   * Apply this variant to the passed target, modifying the document of the target.
   *
   * @param aTarget
   *        The target in the document copy. Never <code>null</code>. It has the same type and
   *        position as the target the variant was created for.
   */
  void apply (@NonNull IMutationTarget aTarget);

  /**
   * @return <code>true</code> if the mutator knows that a document with this variant violates a
   *         constraint that the declaration states (its parameters) or that the schema type of the
   *         target defines, e.g. a value below a declared lower bound. It is used as XML Schema
   *         expectation "invalid" if the declaration has no <code>schema-valid</code> or
   *         <code>schema-invalid</code> flag. Mutators never derive "valid", because constraints
   *         they do not know (patterns, enumerations, assertions) may still apply. Default is
   *         <code>false</code>.
   */
  default boolean isKnownInvalid ()
  {
    return false;
  }

  /**
   * Create a variant from a name and a callback.
   *
   * @param sName
   *        The variant name. May neither be <code>null</code> nor empty.
   * @param aApplier
   *        The callback applying the variant. May not be <code>null</code>.
   * @return A new variant and never <code>null</code>.
   */
  @NonNull
  static IMutationVariant of (@NonNull @Nonempty final String sName, @NonNull final Consumer <IMutationTarget> aApplier)
  {
    return of (sName, false, aApplier);
  }

  /**
   * Create a variant from a name, the knowledge whether it is invalid, and a callback.
   *
   * @param sName
   *        The variant name. May neither be <code>null</code> nor empty.
   * @param bKnownInvalid
   *        <code>true</code> if the variant is known to violate a stated constraint, see
   *        {@link #isKnownInvalid()}.
   * @param aApplier
   *        The callback applying the variant. May not be <code>null</code>.
   * @return A new variant and never <code>null</code>.
   */
  @NonNull
  static IMutationVariant of (@NonNull @Nonempty final String sName,
                              final boolean bKnownInvalid,
                              @NonNull final Consumer <IMutationTarget> aApplier)
  {
    ValueEnforcer.notEmpty (sName, "Name");
    ValueEnforcer.notNull (aApplier, "Applier");
    return new IMutationVariant ()
    {
      @NonNull
      @Nonempty
      public String getName ()
      {
        return sName;
      }

      public void apply (@NonNull final IMutationTarget aTarget)
      {
        aApplier.accept (aTarget);
      }

      public boolean isKnownInvalid ()
      {
        return bKnownInvalid;
      }

      @Override
      public String toString ()
      {
        return sName;
      }
    };
  }
}

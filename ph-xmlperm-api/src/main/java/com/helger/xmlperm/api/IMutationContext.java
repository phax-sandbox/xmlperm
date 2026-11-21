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

import java.nio.file.Path;
import java.util.Random;

import javax.xml.namespace.NamespaceContext;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Node;

import com.helger.annotation.Nonempty;

/**
 * The context of a single mutation declaration, passed to a mutator when it creates the variants.
 *
 * @author Philip Helger
 */
public interface IMutationContext
{
  /**
   * @return The parameters of the declaration, including the common keys like
   *         <code>mutator</code>. Never <code>null</code>.
   */
  @NonNull
  MutationParameters getParameters ();

  /**
   * @return The namespace bindings in scope at the declaration. The default namespace is bound to
   *         the empty prefix if one is declared. Used to resolve qualified names in parameters.
   *         Never <code>null</code>.
   */
  @NonNull
  NamespaceContext getNamespaceContext ();

  /**
   * @return The random number generator to be used for all random values. It is seeded, so that
   *         repeated runs over the same input produce the same output. Never <code>null</code>.
   */
  @NonNull
  Random getRandom ();

  /**
   * Parse an XML fragment from a parameter value. The fragment may contain any content that is
   * allowed inside an element (elements, text, CDATA sections, comments, processing instructions)
   * and may use all namespace prefixes in scope at the declaration.
   *
   * @param sFragment
   *        The fragment source. May not be <code>null</code>.
   * @return A node whose children are the parsed fragment nodes, or <code>null</code> if the
   *         fragment is not well-formed. In that case an error was already added via
   *         {@link #error(String)}.
   */
  @Nullable
  Node parseFragment (@NonNull String sFragment);

  /**
   * Get what the schema says about the character content of a target.
   *
   * @param aTarget
   *        The target. May not be <code>null</code>.
   * @return <code>null</code> if no {@link ISchemaTypeSource} is configured, or if the schema
   *         assigns no simple type to the target (comments, element-only content, absent
   *         attributes, nodes the schema does not cover).
   */
  @Nullable
  SchemaTypeInfo getSchemaTypeInfo (@NonNull IMutationTarget aTarget);

  /**
   * Get what the schema says about the element of a target: for an element target the element
   * itself, for an attribute target the element that owns the attribute.
   *
   * @param aTarget
   *        The target. May not be <code>null</code>.
   * @return <code>null</code> if no {@link ISchemaTypeSource} is configured, for other target
   *         types, or if the schema does not cover the element.
   */
  @Nullable
  SchemaElementInfo getSchemaElementInfo (@NonNull IMutationTarget aTarget);

  /**
   * Resolve a file referenced by a declaration parameter, e.g. a code list. A relative path is
   * resolved against the folder of the input document and then against the configured resource
   * folders; an absolute path is accepted only inside one of these folders. The resolved real path
   * (after symbolic links) must stay inside the folder, so a declaration cannot read arbitrary files.
   *
   * @param sPath
   *        The path as written in the declaration. May not be <code>null</code>.
   * @return The existing, readable file, or <code>null</code> if it cannot be resolved. In that case
   *         an error was already added via {@link #error(String)}.
   */
  @Nullable
  Path resolveResource (@NonNull String sPath);

  /**
   * Add an error for the current declaration. Declarations with errors are not executed.
   *
   * @param sErrorText
   *        The error text. May neither be <code>null</code> nor empty.
   */
  void error (@NonNull @Nonempty String sErrorText);

  /**
   * Add a warning for the current declaration. Warnings do not prevent the execution.
   *
   * @param sWarningText
   *        The warning text. May neither be <code>null</code> nor empty.
   */
  void warn (@NonNull @Nonempty String sWarningText);
}

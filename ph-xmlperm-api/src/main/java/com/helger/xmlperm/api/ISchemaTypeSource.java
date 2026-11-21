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

/**
 * A source of schema types for the targets of mutation declarations, so that mutators can derive
 * values (e.g. bounds) from the schema instead of parameters. It is optional: without a source,
 * mutators rely on their parameters only. Implementations must be thread-safe.
 *
 * @author Philip Helger
 */
public interface ISchemaTypeSource
{
  /**
   * Assess the document that is analysed, as written (including the mutation declarations).
   *
   * @param sDocument
   *        The serialised document. May not be <code>null</code>.
   * @param aWarningHandler
   *        Receives problems that keep the types of some or all nodes unknown, e.g. a construct the
   *        schema processor does not support. May not be <code>null</code>.
   * @return The lookup for the nodes of the document. Never <code>null</code>.
   */
  @NonNull
  ISchemaTypeLookup assess (@NonNull String sDocument, @NonNull Consumer <String> aWarningHandler);
}

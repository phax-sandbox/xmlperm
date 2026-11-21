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

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Document;

/**
 * An evaluator for the <code>xpath</code> key in a version that the engine does not provide
 * itself (the engine evaluates XPath 1.0 with the JDK). It is optional; documents that select
 * another XPath version without a registered evaluator are rejected. Implementations must be
 * thread-safe.
 *
 * @author Philip Helger
 */
public interface IXPathEvaluator
{
  /**
   * Prepare the evaluation of expressions on one analysed document. Called at most once per
   * document, before the first expression is evaluated; the document is not modified while the
   * returned evaluator is used.
   *
   * @param aDoc
   *        The analysed document. May not be <code>null</code>.
   * @return The evaluator for this document. Never <code>null</code>.
   */
  @NonNull
  IXPathDocumentEvaluator createForDocument (@NonNull Document aDoc);
}

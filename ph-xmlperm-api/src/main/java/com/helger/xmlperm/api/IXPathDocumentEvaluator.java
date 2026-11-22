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

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;

/**
 * Evaluates <code>xpath</code> and <code>recompute-*</code> expressions on one document, created by
 * {@link IXPathEvaluator#createForDocument(org.w3c.dom.Document)}. The document must not change
 * while the evaluator is used. Not thread-safe.
 *
 * @author Philip Helger
 */
public interface IXPathDocumentEvaluator
{
  /**
   * Select nodes.
   *
   * @param sExpression
   *        The expression. May not be <code>null</code>.
   * @param aContextNode
   *        The context node: the parent of the declaration. May not be <code>null</code>.
   * @param aDeclaration
   *        The declaration, the value of the variable <code>$pi</code>. May be <code>null</code> if
   *        the declaration is not part of the document - then <code>$pi</code> is not declared.
   * @param aNamespaces
   *        The namespace bindings in scope at the declaration, prefix to URI; the empty prefix is
   *        the default namespace. May not be <code>null</code>.
   * @param aErrorHandler
   *        Receives errors of the expression or its result. May not be <code>null</code>.
   * @return The selected nodes of the document, or <code>null</code> if an error was reported.
   */
  @Nullable
  List <Node> selectNodes (@NonNull String sExpression,
                           @NonNull Node aContextNode,
                           @Nullable ProcessingInstruction aDeclaration,
                           @NonNull Map <String, String> aNamespaces,
                           @NonNull Consumer <String> aErrorHandler);

  /**
   * Evaluate an expression to the string value of its single item, like <code>fn:string</code>.
   *
   * @param sExpression
   *        The expression. May not be <code>null</code>.
   * @param aContextNode
   *        The context node. May not be <code>null</code>.
   * @param aDeclaration
   *        The value of the variable <code>$pi</code>. May be <code>null</code> - then
   *        <code>$pi</code> is not declared.
   * @param aNamespaces
   *        The namespace bindings, prefix to URI; the empty prefix is the default namespace. May not
   *        be <code>null</code>.
   * @param aErrorHandler
   *        Receives errors of the expression, and an error if the result is not exactly one item.
   *        May not be <code>null</code>.
   * @return The string value, or <code>null</code> if an error was reported.
   */
  @Nullable
  String evaluateString (@NonNull String sExpression,
                         @NonNull Node aContextNode,
                         @Nullable ProcessingInstruction aDeclaration,
                         @NonNull Map <String, String> aNamespaces,
                         @NonNull Consumer <String> aErrorHandler);
}

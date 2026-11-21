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
package com.helger.xmlperm.coverage;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;

import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.list.ErrorList;

/**
 * The result of the {@link XmlPermCoverageGenerator}.
 *
 * @param document
 *        The document with the added declarations, <code>null</code> if the input could not be
 *        read.
 * @param declarations
 *        The added declarations in document order.
 * @param errors
 *        Errors and warnings, e.g. a document that cannot be parsed or nodes that cannot be covered.
 * @author Philip Helger
 */
public record XmlPermCoverageResult (@Nullable Document document,
                                     @NonNull ICommonsList <CoverageDeclaration> declarations,
                                     @NonNull ErrorList errors)
{}

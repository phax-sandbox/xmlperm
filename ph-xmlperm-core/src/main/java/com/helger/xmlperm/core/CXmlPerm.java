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
package com.helger.xmlperm.core;

import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsSet;

/**
 * Constants of the XMLPerm mutation declaration notation.
 * <p>
 * A mutation declaration is a processing instruction with the target {@value #PI_TARGET_XMUTE} or
 * {@value #PI_TARGET_XMLPERM}, whose data is a list of <code>key="value"</code> pairs and bare
 * flag keys:
 *
 * <pre>
 * &lt;?xmute mutator="empty" description="Empty name" schema-valid schematron-invalid="BR-DE-5"?&gt;
 * &lt;cbc:Name&gt;Seller&lt;/cbc:Name&gt;
 * </pre>
 *
 * @author Philip Helger
 */
@Immutable
public final class CXmlPerm
{
  /** Processing instruction target compatible with xml-mutate */
  public static final String PI_TARGET_XMUTE = "xmute";
  /** XMLPerm specific processing instruction target with the same syntax */
  public static final String PI_TARGET_XMLPERM = "xmlperm";

  /**
   * Key of the optional document declaration before the root element. Its value is
   * {@value #PI_TARGET_XMUTE} or {@value #PI_TARGET_XMLPERM}; only declarations with that processing
   * instruction target are processed then.
   */
  public static final String KEY_NOTATION = "notation";
  /**
   * Key of the optional document declaration before the root element: the seed for random values,
   * used unless the caller sets a seed explicitly.
   */
  public static final String KEY_SEED = "seed";
  /**
   * Key of the optional document declaration before the root element: the version of the
   * <code>xpath</code> expressions of the document, <code>1.0</code> (default) or <code>3.1</code>.
   */
  public static final String KEY_XPATH_VERSION = "xpath-version";
  /**
   * Key of the optional document declaration before the root element: information where the
   * declarations of the document were generated from, e.g. the XML Schema files of the schema
   * coverage. It has no effect on the processing.
   */
  public static final String KEY_GENERATED_FROM = "generated-from";

  /** The required key with the name of the mutator */
  public static final String KEY_MUTATOR = "mutator";
  /** Optional user defined ID of the declaration */
  public static final String KEY_ID = "id";
  /** Optional description of the declaration */
  public static final String KEY_DESCRIPTION = "description";
  /** Optional tags of the declaration */
  public static final String KEY_TAGS = "tags";
  /**
   * Optional XPath 1.0 expression selecting the target nodes. The context node is the parent of
   * the declaration, the variable <code>$pi</code> refers to the declaration itself.
   */
  public static final String KEY_XPATH = "xpath";
  /** Optional attribute name(s) on the selected element(s) */
  public static final String KEY_ATTRIBUTE = "attribute";
  /**
   * Optional kind of the next sibling to select: <code>element</code> (default), <code>text</code>,
   * <code>cdata</code> or <code>comment</code>
   */
  public static final String KEY_NODE = "node";
  /**
   * Optional name of a variant of the mutator to create; the other variants are not created. May be
   * repeated, one name per key (names may contain commas). The names are those the mutator gives its
   * variants, as listed in the report, e.g. <code>count 0</code>.
   */
  public static final String KEY_VARIANTS = "variants";
  /**
   * Optional XPath expression selecting the elements or attributes whose value is recomputed after
   * the mutation was applied. Must be followed directly by its {@link #KEY_RECOMPUTE_VALUE}. May be
   * repeated as pairs, which are applied in order.
   */
  public static final String KEY_RECOMPUTE_XPATH = "recompute-xpath";
  /**
   * XPath expression whose string value is written to the nodes of the {@link #KEY_RECOMPUTE_XPATH}
   * with the same position, evaluated on the mutated document.
   */
  public static final String KEY_RECOMPUTE_VALUE = "recompute-value";
  /** Expectation flag: the result is valid according to the XML Schema */
  public static final String KEY_SCHEMA_VALID = "schema-valid";
  /** Expectation flag: the result is invalid according to the XML Schema */
  public static final String KEY_SCHEMA_INVALID = "schema-invalid";
  /** Expectation: the listed Schematron rules do not fire */
  public static final String KEY_SCHEMATRON_VALID = "schematron-valid";
  /** Expectation: the listed Schematron rules fire */
  public static final String KEY_SCHEMATRON_INVALID = "schematron-invalid";
  /**
   * Expectation flag: exactly the Schematron rules fire that fire for the document without
   * mutations. Cannot be combined with {@link #KEY_SCHEMATRON_VALID} and
   * {@link #KEY_SCHEMATRON_INVALID}.
   */
  public static final String KEY_SCHEMATRON_UNCHANGED = "schematron-unchanged";

  private static final ICommonsSet <String> COMMON_KEYS = new CommonsHashSet <> (KEY_MUTATOR,
                                                                                 KEY_ID,
                                                                                 KEY_DESCRIPTION,
                                                                                 KEY_TAGS,
                                                                                 KEY_XPATH,
                                                                                 KEY_ATTRIBUTE,
                                                                                 KEY_NODE,
                                                                                 KEY_VARIANTS,
                                                                                 KEY_RECOMPUTE_XPATH,
                                                                                 KEY_RECOMPUTE_VALUE,
                                                                                 KEY_SCHEMA_VALID,
                                                                                 KEY_SCHEMA_INVALID,
                                                                                 KEY_SCHEMATRON_VALID,
                                                                                 KEY_SCHEMATRON_INVALID,
                                                                                 KEY_SCHEMATRON_UNCHANGED);

  private CXmlPerm ()
  {}

  /**
   * Check if a processing instruction target denotes a mutation declaration.
   *
   * @param sPiTarget
   *        The processing instruction target. May be <code>null</code>.
   * @return <code>true</code> if it is {@value #PI_TARGET_XMUTE} or {@value #PI_TARGET_XMLPERM}.
   *         The check is case sensitive, like all XML names.
   */
  public static boolean isDeclarationPiTarget (@Nullable final String sPiTarget)
  {
    return PI_TARGET_XMUTE.equals (sPiTarget) || PI_TARGET_XMLPERM.equals (sPiTarget);
  }

  /**
   * Check if a key is one of the keys of the document declaration.
   *
   * @param sKey
   *        The lower case key. May be <code>null</code>.
   * @return <code>true</code> if it is {@value #KEY_NOTATION}, {@value #KEY_SEED},
   *         {@value #KEY_XPATH_VERSION} or {@value #KEY_GENERATED_FROM}.
   */
  public static boolean isDocumentKey (@Nullable final String sKey)
  {
    return KEY_NOTATION.equals (sKey) ||
           KEY_SEED.equals (sKey) ||
           KEY_XPATH_VERSION.equals (sKey) ||
           KEY_GENERATED_FROM.equals (sKey);
  }

  /**
   * Check if a key is one of the common keys, that are valid for every mutator.
   *
   * @param sKey
   *        The lower case key. May be <code>null</code>.
   * @return <code>true</code> if it is a common key.
   */
  public static boolean isCommonKey (@Nullable final String sKey)
  {
    return sKey != null && COMMON_KEYS.contains (sKey);
  }
}

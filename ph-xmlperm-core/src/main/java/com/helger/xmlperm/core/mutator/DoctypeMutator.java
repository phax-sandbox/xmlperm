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

import java.util.EnumSet;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Element;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.core.XmlPermDoctype;

/**
 * Mutator <code>doctype</code>: adds a document type declaration, to test that consumers reject
 * DTDs (most e-invoicing profiles forbid them) and do not resolve external entities. The payloads
 * are static and harmless: a plain declaration, an internal subset, an internal entity with a
 * reference, an external entity and an external DTD with unresolvable <code>urn:</code> identifiers
 * (no network access), and a parameter entity. There are no entity expansion bombs. The target must
 * be the root element.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class DoctypeMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "doctype";

  /** The system identifier of the external entity */
  public static final String EXTERNAL_ENTITY_SYSTEM_ID = "urn:xmlperm:xxe-probe";
  /** The system identifier of the external DTD */
  public static final String EXTERNAL_DTD_SYSTEM_ID = "urn:xmlperm:dtd-probe";

  private static final String PARAM_PAYLOADS = "payloads";

  private static final String PAYLOAD_DOCTYPE = "doctype";
  private static final String PAYLOAD_INTERNAL_SUBSET = "internal-subset";
  private static final String PAYLOAD_INTERNAL_ENTITY = "internal-entity";
  private static final String PAYLOAD_EXTERNAL_ENTITY = "external-entity";
  private static final String PAYLOAD_EXTERNAL_DTD = "external-dtd";
  private static final String PAYLOAD_PARAMETER_ENTITY = "parameter-entity";
  private static final ICommonsList <String> ALL_PAYLOADS = new CommonsArrayList <> (PAYLOAD_DOCTYPE,
                                                                                    PAYLOAD_INTERNAL_SUBSET,
                                                                                    PAYLOAD_INTERNAL_ENTITY,
                                                                                    PAYLOAD_EXTERNAL_ENTITY,
                                                                                    PAYLOAD_EXTERNAL_DTD,
                                                                                    PAYLOAD_PARAMETER_ENTITY);

  private static final String ENTITY_NAME = "xmlperm";

  /**
   * Constructor
   */
  public DoctypeMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Adds a document type declaration with harmless static payloads",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_PAYLOADS,
                                                                     "Comma separated payloads: doctype, internal-subset, internal-entity, external-entity, external-dtd, parameter-entity (default: all)")));
  }

  private static void _apply (@NonNull final Element aRoot, @NonNull final XmlPermDoctype aDoctype)
  {
    aDoctype.setOnDocument (aRoot.getOwnerDocument ());
    if (aDoctype.entityReference () != null)
      aRoot.insertBefore (aRoot.getOwnerDocument ().createTextNode (XmlPermDoctype.PLACEHOLDER), aRoot.getFirstChild ());
  }

  @NonNull
  private static XmlPermDoctype _create (@NonNull final String sPayload, @NonNull final String sRoot)
  {
    final String sReference = "&" + ENTITY_NAME + ";";
    return switch (sPayload)
    {
      case PAYLOAD_DOCTYPE -> new XmlPermDoctype ("<!DOCTYPE " + sRoot + ">", null);
      case PAYLOAD_INTERNAL_SUBSET -> new XmlPermDoctype ("<!DOCTYPE " + sRoot + " [<!ELEMENT " + sRoot + " ANY>]>", null);
      case PAYLOAD_INTERNAL_ENTITY -> new XmlPermDoctype ("<!DOCTYPE " + sRoot + " [<!ENTITY " + ENTITY_NAME + " \"" + ENTITY_NAME + "\">]>",
                                                          sReference);
      case PAYLOAD_EXTERNAL_ENTITY -> new XmlPermDoctype ("<!DOCTYPE " + sRoot + " [<!ENTITY " + ENTITY_NAME + " SYSTEM \"" +
                                                          EXTERNAL_ENTITY_SYSTEM_ID + "\">]>",
                                                          sReference);
      case PAYLOAD_EXTERNAL_DTD -> new XmlPermDoctype ("<!DOCTYPE " + sRoot + " SYSTEM \"" + EXTERNAL_DTD_SYSTEM_ID + "\">", null);
      default -> new XmlPermDoctype ("<!DOCTYPE " + sRoot + " [<!ENTITY % " + ENTITY_NAME + " \"\">%" + ENTITY_NAME + ";]>", null);
    };
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (!isRootElement (aTarget))
    {
      aCtx.error ("The mutator '" + NAME + "' changes the whole document and requires the root element as target");
      return ret;
    }
    final ICommonsList <String> aPayloads = getKeywords (aCtx, PARAM_PAYLOADS, ALL_PAYLOADS, ALL_PAYLOADS);
    if (aPayloads == null)
      return ret;
    final String sRoot = aTarget.getNode ().getNodeName ();
    for (final String sPayload : aPayloads)
    {
      final XmlPermDoctype aDoctype = _create (sPayload, sRoot);
      ret.add (IMutationVariant.of (sPayload, t -> _apply ((Element) t.getNode (), aDoctype)));
    }
    return ret;
  }
}

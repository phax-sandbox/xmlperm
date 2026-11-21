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

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.core.XmlPermXmlDeclaration;

/**
 * Mutator <code>xml-declaration</code>: writes the XML declaration differently - none at all,
 * without encoding, with single quotes, with <code>standalone="yes"</code> and
 * <code>standalone="no"</code>, and with <code>version="1.1"</code>. The content stays the same.
 * The target must be the root element.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class XmlDeclarationMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "xml-declaration";

  /**
   * A variant.
   *
   * @param name
   *        The variant name.
   * @param declaration
   *        The declaration to write.
   */
  private record Variant (@NonNull String name, @NonNull XmlPermXmlDeclaration declaration)
  {}

  private static final ICommonsList <Variant> VARIANTS = new CommonsArrayList <> (new Variant ("no XML declaration",
                                                                                              new XmlPermXmlDeclaration (true, "1.0", false, null, '"')),
                                                                                 new Variant ("without encoding",
                                                                                              new XmlPermXmlDeclaration (false, "1.0", false, null, '"')),
                                                                                 new Variant ("single quotes",
                                                                                              new XmlPermXmlDeclaration (false, "1.0", true, null, '\'')),
                                                                                 new Variant ("standalone yes",
                                                                                              new XmlPermXmlDeclaration (false, "1.0", true, "yes", '"')),
                                                                                 new Variant ("standalone no",
                                                                                              new XmlPermXmlDeclaration (false, "1.0", true, "no", '"')),
                                                                                 new Variant ("version 1.1",
                                                                                              new XmlPermXmlDeclaration (false, "1.1", true, null, '"')));

  /**
   * Constructor
   */
  public XmlDeclarationMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Writes the XML declaration differently: none, without encoding, single quotes, standalone, version 1.1",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> ());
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
    for (final Variant aVariant : VARIANTS)
      ret.add (IMutationVariant.of (aVariant.name (), t -> aVariant.declaration ().setOnDocument (t.getNode ().getOwnerDocument ())));
    return ret;
  }
}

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
package com.helger.xmlperm.schematron.coverage;

import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.io.resource.IReadableResource;
import com.helger.schematron.SchematronException;
import com.helger.schematron.exchange.PSReader;
import com.helger.schematron.model.PSSchema;
import com.helger.schematron.preprocess.PSPreprocessor;

/**
 * Reads the rules of a Schematron for the coverage: the Schematron is read with the ph-schematron
 * object model and preprocessed (includes resolved, abstract patterns instantiated), without
 * converting it to XSLT.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlPermSchematronRules
{
  private XmlPermSchematronRules ()
  {}

  /**
   * Read and preprocess a Schematron.
   *
   * @param aResource
   *        The Schematron file. May not be <code>null</code>.
   * @param aErrorHandler
   *        Receives the error text if the Schematron cannot be read. May not be <code>null</code>.
   * @return The preprocessed Schematron, or <code>null</code> if it cannot be read.
   */
  @Nullable
  public static PSSchema read (@NonNull final IReadableResource aResource, @NonNull final Consumer <String> aErrorHandler)
  {
    ValueEnforcer.notNull (aResource, "Resource");
    ValueEnforcer.notNull (aErrorHandler, "ErrorHandler");
    try
    {
      final PSSchema aSchema = new PSReader (aResource).readSchema ();
      final PSSchema ret = PSPreprocessor.createPreprocessorWithoutInformationLoss (XPathQueryBindingTransform.INSTANCE)
                                         .getAsPreprocessedSchema (aSchema);
      if (ret == null)
        aErrorHandler.accept ("The Schematron '" + aResource.getPath () + "' cannot be preprocessed");
      return ret;
    }
    catch (final SchematronException ex)
    {
      aErrorHandler.accept ("The Schematron '" + aResource.getPath () + "' cannot be read: " + ex.getMessage ());
      return null;
    }
  }
}

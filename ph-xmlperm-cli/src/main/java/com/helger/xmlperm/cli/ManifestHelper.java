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
package com.helger.xmlperm.cli;

import java.io.File;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.diagnostics.error.IError;
import com.helger.json.IJsonArray;
import com.helger.json.IJsonObject;
import com.helger.json.JsonArray;
import com.helger.json.JsonObject;
import com.helger.phoxtrot.xsd.XsdError;
import com.helger.xmlperm.api.CXMLPermVersion;
import com.helger.xmlperm.api.MutationParameters;
import com.helger.xmlperm.core.EExpectedValidity;
import com.helger.xmlperm.core.MutationDeclaration;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XMLPermSettings;
import com.helger.xmlperm.xsd.XsdCheckResult;

/**
 * Creates the JSON objects of the manifest, that describes what a run created: for each input its
 * declarations, and for each created document the applied mutations and the XML Schema validation
 * result. Field names are stable; fields without a value are omitted.
 *
 * @author Philip Helger
 */
@Immutable
final class ManifestHelper
{
  /** The file name of the manifest in the output directory */
  static final String MANIFEST_FILENAME = "xmlperm-manifest.json";

  private ManifestHelper ()
  {}

  /**
   * @param aSettings
   *        The engine settings. May not be <code>null</code>.
   * @param aXsdOptions
   *        The XML Schema options. May not be <code>null</code>.
   * @return The JSON of the run settings. Never <code>null</code>.
   */
  @NonNull
  static IJsonObject getSettingsJson (@NonNull final XMLPermSettings aSettings,
                                      @NonNull final CliXsdOptions aXsdOptions)
  {
    final IJsonObject ret = new JsonObject ();
    if (aSettings.isSeedExplicit ())
      ret.add ("seed", aSettings.getSeed ());
    ret.add ("combine", aSettings.isCombine ());
    if (aSettings.isCombine ())
      ret.add ("maxCombinations", aSettings.getMaxCombinations ());
    if (aXsdOptions.isValidationRequested ())
    {
      final IJsonArray aXsds = new JsonArray ();
      for (final File aFile : aXsdOptions.getAllXsdFiles ())
        aXsds.add (aFile.getPath ());
      ret.add ("xsd", aXsds);
      ret.add ("xsdVersion", aXsdOptions.m_sXsdVersion);
    }
    return ret;
  }

  /**
   * @param aSettingsJson
   *        The JSON of the settings. May not be <code>null</code>.
   * @param aInputsJson
   *        The JSON of all inputs. May not be <code>null</code>.
   * @return The JSON of the whole manifest. Never <code>null</code>.
   */
  @NonNull
  static IJsonObject getManifestJson (@NonNull final IJsonObject aSettingsJson, @NonNull final IJsonArray aInputsJson)
  {
    return new JsonObject ().add ("xmlperm", CXMLPermVersion.BUILD_VERSION)
                            .add ("settings", aSettingsJson)
                            .add ("inputs", aInputsJson);
  }

  /**
   * @param aErrors
   *        The errors of an analysis. May not be <code>null</code>.
   * @return The JSON array with the text of each error. Never <code>null</code>.
   */
  @NonNull
  static IJsonArray getErrorsJson (@NonNull final Iterable <? extends IError> aErrors)
  {
    final IJsonArray ret = new JsonArray ();
    for (final IError aError : aErrors)
      ret.add (aError.getAsStringLocaleIndepdent ());
    return ret;
  }

  /**
   * @param aDecl
   *        The declaration. May not be <code>null</code>.
   * @return The JSON of the declaration. Never <code>null</code>.
   */
  @NonNull
  static IJsonObject getDeclarationJson (@NonNull final MutationDeclaration aDecl)
  {
    final IJsonObject ret = new JsonObject ().add ("index", aDecl.getIndex ())
                                             .add ("line", aDecl.getLineNumber ())
                                             .add ("pi", aDecl.getPITarget ())
                                             .addIfNotNull ("mutator", aDecl.getMutatorName ())
                                             .addIfNotNull ("id", aDecl.getID ())
                                             .addIfNotNull ("description", aDecl.getDescription ())
                                             .add ("schemaExpectation", aDecl.getSchemaExpectation ().getID ());

    // All key/value pairs as written, including the ones above
    final MutationParameters aParams = aDecl.getParameters ();
    if (aParams != null)
    {
      final IJsonArray aParamsJson = new JsonArray ();
      for (final MutationParameters.Entry aEntry : aParams.getAllEntries ())
        aParamsJson.add (new JsonObject ().add ("key", aEntry.key ()).addIfNotNull ("value", aEntry.value ()));
      ret.add ("parameters", aParamsJson);
    }

    final IJsonArray aTargets = new JsonArray ();
    for (final MutationDeclaration.Target aTarget : aDecl.getAllTargets ())
      aTargets.add (new JsonObject ().add ("node", aTarget.getTarget ().getDisplayName ())
                                     .add ("variants", aTarget.getVariantCount ()));
    ret.add ("targets", aTargets);
    ret.add ("variants", aDecl.getVariantCount ());
    return ret;
  }

  /**
   * @param aCheck
   *        The XML Schema check result. May not be <code>null</code>.
   * @return The JSON of the check result. Never <code>null</code>.
   */
  @NonNull
  static IJsonObject getXsdCheckJson (@NonNull final XsdCheckResult aCheck)
  {
    final IJsonObject ret = new JsonObject ().add ("expected", aCheck.expected ().getID ())
                                             .add ("verdict", aCheck.verdict ().getID ())
                                             .add ("expectationMet", aCheck.isExpectationMet ());
    if (!aCheck.errors ().isEmpty ())
    {
      final IJsonArray aErrors = new JsonArray ();
      for (final XsdError aError : aCheck.errors ())
      {
        final IJsonObject aErrorJson = new JsonObject ();
        if (aError.line () > 0)
          aErrorJson.add ("line", aError.line ());
        if (aError.column () > 0)
          aErrorJson.add ("column", aError.column ());
        if (!aError.code ().isEmpty ())
          aErrorJson.add ("code", aError.code ());
        aErrorJson.add ("message", aError.message ());
        if (!aError.path ().isEmpty ())
          aErrorJson.add ("path", aError.path ());
        aErrors.add (aErrorJson);
      }
      ret.add ("errors", aErrors);
    }
    return ret;
  }

  /**
   * @param aResult
   *        The created document. May not be <code>null</code>.
   * @param sFilename
   *        The file name of the document. May not be <code>null</code>.
   * @param aCheck
   *        The XML Schema check result. May be <code>null</code> if no validation was done.
   * @return The JSON of the created document. Never <code>null</code>.
   */
  @NonNull
  static IJsonObject getDocumentJson (@NonNull final MutationResult aResult,
                                      @NonNull final String sFilename,
                                      @Nullable final XsdCheckResult aCheck)
  {
    final IJsonArray aMutations = new JsonArray ();
    for (final MutationResult.AppliedMutation aApplied : aResult.getAllAppliedMutations ())
    {
      final IJsonObject aMutation = new JsonObject ().add ("declaration", aApplied.declaration ().getIndex ())
                                                     .add ("variant", aApplied.variantIndex ())
                                                     .add ("name", aApplied.variantName ());
      if (aApplied.knownInvalid ())
        aMutation.add ("knownInvalid", true);
      aMutations.add (aMutation);
    }
    final EExpectedValidity eExpected = aResult.getSchemaExpectation ();
    final IJsonObject ret = new JsonObject ().add ("file", sFilename)
                                             .add ("mutations", aMutations)
                                             .add ("schemaExpectation", eExpected.getID ());
    if (eExpected != EExpectedValidity.UNSPECIFIED)
      ret.add ("schemaExpectationSource", aResult.isSchemaExpectationDerived () ? "derived" : "declared");
    if (aCheck != null)
      ret.add ("xsd", getXsdCheckJson (aCheck));
    return ret;
  }
}

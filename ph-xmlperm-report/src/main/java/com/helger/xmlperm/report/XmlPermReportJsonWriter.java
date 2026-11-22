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
package com.helger.xmlperm.report;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.json.IJsonArray;
import com.helger.json.IJsonObject;
import com.helger.json.JsonArray;
import com.helger.json.JsonObject;
import com.helger.json.serialize.JsonWriter;
import com.helger.json.serialize.JsonWriterSettings;

/**
 * Writes an {@link XmlPermReport} as JSON. Lists are arrays with plural names
 * (<code>inputs</code>, <code>declarations</code>, ...), optional values are omitted when not set,
 * <code>false</code> flags too.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlPermReportJsonWriter
{
  private XmlPermReportJsonWriter ()
  {}

  @NonNull
  private static IJsonArray _getStringArray (@NonNull final Iterable <String> aValues)
  {
    final IJsonArray ret = new JsonArray ();
    for (final String sValue : aValues)
      ret.add (sValue);
    return ret;
  }

  @NonNull
  private static IJsonObject _getSettings (final XmlPermReport.@NonNull Settings aSettings)
  {
    final IJsonObject ret = new JsonObject ();
    if (aSettings.seed () != null)
      ret.add ("seed", aSettings.seed ().longValue ());
    ret.add ("combine", aSettings.combine ());
    if (aSettings.maxCombinations () != null)
      ret.add ("maxCombinations", aSettings.maxCombinations ().longValue ());
    if (aSettings.schema () != null)
    {
      ret.add ("xsd", _getStringArray (aSettings.schema ().files ()));
      ret.add ("xsdVersion", aSettings.schema ().version ());
    }
    final IJsonArray aMutators = new JsonArray ();
    for (final XmlPermReport.Mutator aMutator : aSettings.mutators ())
    {
      final IJsonObject aMutatorJson = new JsonObject ().add ("name", aMutator.name ());
      if (aMutator.aliases ().isNotEmpty ())
        aMutatorJson.add ("aliases", _getStringArray (aMutator.aliases ()));
      aMutators.add (aMutatorJson);
    }
    ret.add ("mutators", aMutators);
    if (aSettings.schematron () != null)
      ret.add ("schematron",
               new JsonObject ().add ("files", _getStringArray (aSettings.schematron ().files ()))
                                .add ("converter", aSettings.schematron ().converter ()));
    if (aSettings.resourceDirectories ().isNotEmpty ())
      ret.add ("resourceDirectories", _getStringArray (aSettings.resourceDirectories ()));
    return ret;
  }

  @NonNull
  private static IJsonObject _getDeclaration (final XmlPermReport.@NonNull Declaration aDecl)
  {
    final IJsonObject ret = new JsonObject ().add ("index", aDecl.index ());
    if (aDecl.line () != null)
      ret.add ("line", aDecl.line ().intValue ());
    ret.add ("pi", aDecl.pi ())
       .addIfNotNull ("mutator", aDecl.mutator ())
       .addIfNotNull ("id", aDecl.id ())
       .addIfNotNull ("description", aDecl.description ())
       .add ("schemaExpectation", aDecl.schemaExpectation ().getID ());
    final IJsonArray aParams = new JsonArray ();
    for (final XmlPermReport.Parameter aParam : aDecl.parameters ())
      aParams.add (new JsonObject ().add ("key", aParam.key ()).addIfNotNull ("value", aParam.value ()));
    ret.add ("parameters", aParams);
    final IJsonArray aTargets = new JsonArray ();
    for (final XmlPermReport.Target aTarget : aDecl.targets ())
      aTargets.add (new JsonObject ().add ("node", aTarget.node ()).add ("variants", aTarget.variants ()));
    ret.add ("targets", aTargets);
    ret.add ("variants", aDecl.variants ());
    return ret;
  }

  @NonNull
  private static IJsonObject _getXsdCheck (final XmlPermReport.@NonNull XsdCheck aCheck)
  {
    final IJsonObject ret = new JsonObject ().add ("expected", aCheck.expected ().getID ())
                                             .add ("verdict", aCheck.verdict ())
                                             .add ("expectationMet", aCheck.expectationMet ());
    if (aCheck.errors ().isNotEmpty ())
    {
      final IJsonArray aErrors = new JsonArray ();
      for (final XmlPermReport.XsdError aError : aCheck.errors ())
      {
        final IJsonObject aErrorJson = new JsonObject ();
        if (aError.line () != null)
          aErrorJson.add ("line", aError.line ().intValue ());
        if (aError.column () != null)
          aErrorJson.add ("column", aError.column ().intValue ());
        aErrorJson.addIfNotNull ("code", aError.code ())
                  .add ("message", aError.message ())
                  .addIfNotNull ("path", aError.path ());
        aErrors.add (aErrorJson);
      }
      ret.add ("errors", aErrors);
    }
    return ret;
  }

  @NonNull
  private static IJsonObject _getSchematronCheck (final XmlPermReport.@NonNull SchematronCheck aCheck)
  {
    final IJsonObject ret = new JsonObject ();
    if (aCheck.toFire ().isNotEmpty ())
      ret.add ("toFire", _getStringArray (aCheck.toFire ()));
    if (aCheck.notToFire ().isNotEmpty ())
      ret.add ("notToFire", _getStringArray (aCheck.notToFire ()));
    if (aCheck.unchanged ())
      ret.add ("unchanged", true);
    ret.add ("expectationMet", aCheck.expectationMet ()).addIfNotNull ("error", aCheck.error ());
    if (aCheck.fired ().isNotEmpty ())
    {
      final IJsonArray aFired = new JsonArray ();
      for (final XmlPermReport.SchematronRule aRule : aCheck.fired ())
      {
        final IJsonObject aRuleJson = new JsonObject ().addIfNotNull ("id", aRule.id ());
        if (aRule.report ())
          aRuleJson.add ("report", true);
        aRuleJson.addIfNotNull ("flag", aRule.flag ())
                 .add ("location", aRule.location ())
                 .add ("test", aRule.test ())
                 .add ("text", aRule.text ());
        aFired.add (aRuleJson);
      }
      ret.add ("fired", aFired);
    }
    return ret;
  }

  @NonNull
  private static IJsonObject _getDocument (final XmlPermReport.@NonNull Document aDoc)
  {
    final IJsonArray aMutations = new JsonArray ();
    for (final XmlPermReport.Mutation aMutation : aDoc.mutations ())
    {
      final IJsonObject aMutationJson = new JsonObject ().add ("declaration", aMutation.declaration ())
                                                         .add ("variant", aMutation.variant ())
                                                         .add ("name", aMutation.name ());
      if (aMutation.knownInvalid ())
        aMutationJson.add ("knownInvalid", true);
      if (aMutation.recomputed ().isNotEmpty ())
        aMutationJson.add ("recomputed", _getStringArray (aMutation.recomputed ()));
      aMutations.add (aMutationJson);
    }
    final IJsonObject ret = new JsonObject ().add ("file", aDoc.file ())
                                             .add ("mutations", aMutations)
                                             .add ("schemaExpectation", aDoc.schemaExpectation ().getID ())
                                             .addIfNotNull ("schemaExpectationSource",
                                                            aDoc.getSchemaExpectationSourceID ());
    if (aDoc.xsd () != null)
      ret.add ("xsd", _getXsdCheck (aDoc.xsd ()));
    if (aDoc.schematron () != null)
      ret.add ("schematron", _getSchematronCheck (aDoc.schematron ()));
    return ret;
  }

  @NonNull
  private static IJsonObject _getInput (final XmlPermReport.@NonNull Input aInput)
  {
    final IJsonObject ret = new JsonObject ().add ("file", aInput.getFile ())
                                             .add ("baseName", aInput.getBaseName ())
                                             .add ("seed", aInput.getSeed ())
                                             .add ("seedSource", aInput.getSeedSource ().getID ())
                                             .addIfNotNull ("notation", aInput.getNotation ())
                                             .add ("xpathVersion", aInput.getXPathVersion ().getID ());
    if (aInput.getAllMessages ().isNotEmpty ())
    {
      final IJsonArray aMessages = new JsonArray ();
      for (final XmlPermReport.Message aMessage : aInput.getAllMessages ())
      {
        final IJsonObject aMessageJson = new JsonObject ().add ("level", aMessage.getLevelID ());
        if (aMessage.line () != null)
          aMessageJson.add ("line", aMessage.line ().intValue ());
        aMessages.add (aMessageJson.add ("text", aMessage.text ()));
      }
      ret.add ("messages", aMessages);
    }
    final IJsonArray aDecls = new JsonArray ();
    for (final XmlPermReport.Declaration aDecl : aInput.getAllDeclarations ())
      aDecls.add (_getDeclaration (aDecl));
    ret.add ("declarations", aDecls);
    if (aInput.getBaseDocument () != null || aInput.getBaseDocumentSchematron () != null)
    {
      final IJsonObject aBase = new JsonObject ();
      if (aInput.getBaseDocument () != null)
        aBase.add ("xsd", _getXsdCheck (aInput.getBaseDocument ()));
      if (aInput.getBaseDocumentSchematron () != null)
        aBase.add ("schematron", _getSchematronCheck (aInput.getBaseDocumentSchematron ()));
      ret.add ("baseDocument", aBase);
    }
    final IJsonArray aDocs = new JsonArray ();
    for (final XmlPermReport.Document aDoc : aInput.getAllDocuments ())
      aDocs.add (_getDocument (aDoc));
    ret.add ("documents", aDocs);
    return ret;
  }

  /**
   * @param aReport
   *        The report. May not be <code>null</code>.
   * @return The report as JSON object. Never <code>null</code>.
   */
  @NonNull
  public static IJsonObject getAsJson (@NonNull final XmlPermReport aReport)
  {
    final IJsonArray aInputs = new JsonArray ();
    for (final XmlPermReport.Input aInput : aReport.getAllInputs ())
      aInputs.add (_getInput (aInput));
    final XmlPermReport.Summary aSummary = aReport.getSummary ();
    return new JsonObject ().add ("xmlperm", aReport.getXmlPermVersion ())
                            .add ("settings", _getSettings (aReport.getSettings ()))
                            .add ("inputs", aInputs)
                            .add ("summary",
                                  new JsonObject ().add ("inputs", aSummary.inputs ())
                                                   .add ("failedInputs", aSummary.failedInputs ())
                                                   .add ("documents", aSummary.documents ())
                                                   .add ("expectationsNotMet", aSummary.expectationsNotMet ()));
  }

  /**
   * @param aReport
   *        The report. May not be <code>null</code>.
   * @param aSettings
   *        The JSON writer settings. May be <code>null</code> for indented output with a final
   *        newline.
   * @return The report as JSON text. Never <code>null</code>.
   */
  @NonNull
  public static String getAsString (@NonNull final XmlPermReport aReport, @Nullable final JsonWriterSettings aSettings)
  {
    final JsonWriterSettings aRealSettings = aSettings != null ? aSettings
                                                               : new JsonWriterSettings ().setIndentEnabled (true)
                                                                                          .setWriteNewlineAtEnd (true);
    return new JsonWriter (aRealSettings).writeAsString (getAsJson (aReport));
  }
}

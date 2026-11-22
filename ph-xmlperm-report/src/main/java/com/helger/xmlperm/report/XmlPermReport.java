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

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.IError;
import com.helger.xmlperm.api.CXmlPermVersion;
import com.helger.xmlperm.api.IMutatorSpi;
import com.helger.xmlperm.api.MutationParameters;
import com.helger.xmlperm.core.EExpectedValidity;
import com.helger.xmlperm.core.ESeedSource;
import com.helger.xmlperm.core.EXPathVersion;
import com.helger.xmlperm.core.MutationDeclaration;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermSettings;

/**
 * The report of an XMLPerm run: the effective settings, and per input the seed, the declarations
 * and the created documents with their expectations and validation results. It is filled while
 * the run proceeds and written with {@link XmlPermReportJsonWriter} or
 * {@link XmlPermReportXmlWriter}. It contains no timestamp, so repeated runs with the same seed
 * create the same report.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class XmlPermReport
{
  /**
   * A registered mutator.
   *
   * @param name
   *        The name.
   * @param aliases
   *        The aliases, maybe empty.
   */
  public record Mutator (@NonNull @Nonempty String name, @NonNull ICommonsList <String> aliases)
  {}

  /**
   * The XML Schema used for validation.
   *
   * @param files
   *        The schema files as given.
   * @param version
   *        The XML Schema version, e.g. <code>1.0</code>.
   */
  public record Schema (@NonNull ICommonsList <String> files, @NonNull @Nonempty String version)
  {}

  /**
   * The Schematrons used for validation.
   *
   * @param files
   *        The Schematron or XSLT files as given.
   * @param converter
   *        How Schematron files are converted, e.g. <code>schxslt2</code>; <code>xslt</code> for
   *        precompiled XSLT files.
   */
  public record SchematronSettings (@NonNull ICommonsList <String> files, @NonNull @Nonempty String converter)
  {}

  /**
   * The effective settings of the run.
   *
   * @param combine
   *        <code>true</code> for combine mode.
   * @param maxCombinations
   *        The maximum number of documents per input in combine mode, <code>null</code> in single
   *        mode.
   * @param seed
   *        The seed given by the caller, <code>null</code> if none (then each input uses its own,
   *        see {@link Input#getSeed()}).
   * @param schema
   *        The XML Schema used for validation, <code>null</code> if none.
   * @param mutators
   *        The registered mutators.
   * @param resourceDirectories
   *        The further folders declarations may read files from (besides the folder of each input).
   * @param schematron
   *        The Schematrons used for validation, <code>null</code> if none.
   */
  public record Settings (boolean combine,
                          @Nullable Long maxCombinations,
                          @Nullable Long seed,
                          @Nullable Schema schema,
                          @NonNull ICommonsList <Mutator> mutators,
                          @NonNull ICommonsList <String> resourceDirectories,
                          @Nullable SchematronSettings schematron)
  {
    /**
     * Create the settings part from the engine settings.
     *
     * @param aSettings
     *        The engine settings. May not be <code>null</code>.
     * @param aSchema
     *        The XML Schema used for validation. May be <code>null</code>.
     * @param aSchematron
     *        The Schematrons used for validation. May be <code>null</code>.
     * @return The settings. Never <code>null</code>.
     */
    @NonNull
    public static Settings of (@NonNull final XmlPermSettings aSettings,
                               @Nullable final Schema aSchema,
                               @Nullable final SchematronSettings aSchematron)
    {
      final ICommonsList <Mutator> aMutators = new CommonsArrayList <> ();
      for (final IMutatorSpi aMutator : aSettings.getMutatorRegistry ().getAllMutators ())
        aMutators.add (new Mutator (aMutator.getName (), new CommonsArrayList <> (aMutator.getAllAliases ())));
      final ICommonsList <String> aResourceDirectories = new CommonsArrayList <> ();
      for (final Path aDir : aSettings.getAllResourceDirectories ())
        aResourceDirectories.add (aDir.toString ());
      return new Settings (aSettings.isCombine (),
                           aSettings.isCombine () ? Long.valueOf (aSettings.getMaxCombinations ()) : null,
                           aSettings.isSeedExplicit () ? Long.valueOf (aSettings.getSeed ()) : null,
                           aSchema,
                           aMutators,
                           aResourceDirectories,
                           aSchematron);
    }
  }

  /**
   * A warning or error of the analysis of an input.
   *
   * @param error
   *        <code>true</code> for an error, <code>false</code> for a warning.
   * @param line
   *        The line, <code>null</code> if unknown.
   * @param text
   *        The text.
   */
  public record Message (boolean error, @Nullable Integer line, @NonNull String text)
  {
    /**
     * @return <code>error</code> or <code>warning</code>.
     */
    @NonNull
    @Nonempty
    public String getLevelID ()
    {
      return error ? "error" : "warning";
    }

    /**
     * @param aError
     *        The error of the analysis. May not be <code>null</code>.
     * @return The message. Never <code>null</code>.
     */
    @NonNull
    public static Message of (@NonNull final IError aError)
    {
      final int nLine = aError.getErrorLocation ().getLineNumber ();
      return new Message (aError.isError (),
                          nLine > 0 ? Integer.valueOf (nLine) : null,
                          aError.getErrorText (Locale.ROOT));
    }
  }

  /**
   * A key/value pair of a declaration, as written.
   *
   * @param key
   *        The lower case key.
   * @param value
   *        The value, <code>null</code> for a flag.
   */
  public record Parameter (@NonNull @Nonempty String key, @Nullable String value)
  {}

  /**
   * A resolved target of a declaration.
   *
   * @param node
   *        The display name of the node.
   * @param variants
   *        The number of variants for it.
   */
  public record Target (@NonNull @Nonempty String node, @Nonnegative int variants)
  {}

  /**
   * A mutation declaration of an input.
   *
   * @param index
   *        The 1-based index.
   * @param line
   *        The line of the processing instruction, <code>null</code> if unknown.
   * @param pi
   *        The processing instruction target.
   * @param mutator
   *        The mutator name as written, <code>null</code> if missing.
   * @param id
   *        The user defined ID, <code>null</code> if none.
   * @param description
   *        The description, <code>null</code> if none.
   * @param schemaExpectation
   *        The declared expectation.
   * @param parameters
   *        All key/value pairs as written; empty if the declaration could not be parsed.
   * @param targets
   *        The resolved targets.
   * @param variants
   *        The total number of variants.
   */
  public record Declaration (@Nonnegative int index,
                             @Nullable Integer line,
                             @NonNull @Nonempty String pi,
                             @Nullable String mutator,
                             @Nullable String id,
                             @Nullable String description,
                             @NonNull EExpectedValidity schemaExpectation,
                             @NonNull ICommonsList <Parameter> parameters,
                             @NonNull ICommonsList <Target> targets,
                             @Nonnegative int variants)
  {
    /**
     * @param aDecl
     *        The analysed declaration. May not be <code>null</code>.
     * @return The declaration. Never <code>null</code>.
     */
    @NonNull
    public static Declaration of (@NonNull final MutationDeclaration aDecl)
    {
      final ICommonsList <Parameter> aParams = new CommonsArrayList <> ();
      final MutationParameters aMP = aDecl.getParameters ();
      if (aMP != null)
        for (final MutationParameters.Entry aEntry : aMP.getAllEntries ())
          aParams.add (new Parameter (aEntry.key (), aEntry.value ()));
      final ICommonsList <Target> aTargets = new CommonsArrayList <> ();
      for (final MutationDeclaration.Target aTarget : aDecl.getAllTargets ())
        aTargets.add (new Target (aTarget.getTarget ().getDisplayName (), aTarget.getVariantCount ()));
      return new Declaration (aDecl.getIndex (),
                              aDecl.getLineNumber () > 0 ? Integer.valueOf (aDecl.getLineNumber ()) : null,
                              aDecl.getPiTarget (),
                              aDecl.getMutatorName (),
                              aDecl.getID (),
                              aDecl.getDescription (),
                              aDecl.getSchemaExpectation (),
                              aParams,
                              aTargets,
                              aDecl.getVariantCount ());
    }
  }

  /**
   * An error of an XML Schema validation.
   *
   * @param line
   *        The line, <code>null</code> if unknown.
   * @param column
   *        The column, <code>null</code> if unknown.
   * @param code
   *        The error code (e.g. <code>cvc-enumeration-valid</code>), <code>null</code> if none.
   * @param message
   *        The message.
   * @param path
   *        The path of the element, <code>null</code> if unknown.
   */
  public record XsdError (@Nullable Integer line,
                          @Nullable Integer column,
                          @Nullable String code,
                          @NonNull String message,
                          @Nullable String path)
  {}

  /**
   * The XML Schema validation of a document.
   *
   * @param expected
   *        The expectation it was checked against.
   * @param verdict
   *        <code>valid</code>, <code>invalid</code> or <code>no-verdict</code>.
   * @param expectationMet
   *        <code>true</code> if the verdict meets the expectation.
   * @param errors
   *        The validation errors.
   */
  public record XsdCheck (@NonNull EExpectedValidity expected,
                          @NonNull @Nonempty String verdict,
                          boolean expectationMet,
                          @NonNull ICommonsList <XsdError> errors)
  {}

  /**
   * A Schematron rule that fired.
   *
   * @param id
   *        The ID of the assertion or report, <code>null</code> if none.
   * @param report
   *        <code>true</code> for a successful report, <code>false</code> for a failed assertion.
   * @param flag
   *        The flag, <code>null</code> if none.
   * @param location
   *        The XPath of the node.
   * @param test
   *        The test expression.
   * @param text
   *        The message text.
   */
  public record SchematronRule (@Nullable String id,
                                boolean report,
                                @Nullable String flag,
                                @NonNull String location,
                                @NonNull String test,
                                @NonNull String text)
  {}

  /**
   * The Schematron validation of a document.
   *
   * @param toFire
   *        The IDs of the rules that must fire. With <code>unchanged</code> the rules that fire for
   *        the document without mutations (a rule without ID as <code>(test ...)</code>).
   * @param notToFire
   *        The IDs of the rules that must not fire.
   * @param unchanged
   *        <code>true</code> if no other rule than those of <code>toFire</code> may fire
   *        (<code>schematron-unchanged</code>).
   * @param fired
   *        The rules that fired.
   * @param expectationMet
   *        <code>true</code> if the expectations are met.
   * @param error
   *        The error text if the validation failed, else <code>null</code>.
   */
  public record SchematronCheck (@NonNull ICommonsList <String> toFire,
                                 @NonNull ICommonsList <String> notToFire,
                                 boolean unchanged,
                                 @NonNull ICommonsList <SchematronRule> fired,
                                 boolean expectationMet,
                                 @Nullable String error)
  {}

  /**
   * A mutation applied to a document.
   *
   * @param declaration
   *        The 1-based index of the declaration.
   * @param variant
   *        The 1-based index of the variant within the declaration.
   * @param name
   *        The variant name.
   * @param knownInvalid
   *        <code>true</code> if the mutator knows the variant to be invalid.
   * @param recomputed
   *        The values recomputed after the variant was applied, one <code>xpath = 'value'</code>
   *        per <code>recompute-xpath</code>/<code>recompute-value</code> pair. May be empty.
   */
  public record Mutation (@Nonnegative int declaration,
                          @Nonnegative int variant,
                          @NonNull @Nonempty String name,
                          boolean knownInvalid,
                          @NonNull ICommonsList <String> recomputed)
  {}

  /**
   * A created document.
   *
   * @param file
   *        The file name, relative to the output directory.
   * @param mutations
   *        The applied mutations (several in combine mode).
   * @param schemaExpectation
   *        The XML Schema expectation.
   * @param schemaExpectationDerived
   *        <code>true</code> if the expectation is derived from the variants, not declared. Only
   *        meaningful if the expectation is not unspecified.
   * @param xsd
   *        The XML Schema validation, <code>null</code> if not validated.
   * @param schematron
   *        The Schematron validation, <code>null</code> if not validated.
   */
  public record Document (@NonNull @Nonempty String file,
                          @NonNull ICommonsList <Mutation> mutations,
                          @NonNull EExpectedValidity schemaExpectation,
                          boolean schemaExpectationDerived,
                          @Nullable XsdCheck xsd,
                          @Nullable SchematronCheck schematron)
  {
    /**
     * @return <code>declared</code> or <code>derived</code>, or <code>null</code> if there is no
     *         expectation.
     */
    @Nullable
    public String getSchemaExpectationSourceID ()
    {
      if (schemaExpectation == EExpectedValidity.UNSPECIFIED)
        return null;
      return schemaExpectationDerived ? "derived" : "declared";
    }

    /**
     * @param aResult
     *        The created document. May not be <code>null</code>.
     * @param sFile
     *        The file name. May neither be <code>null</code> nor empty.
     * @param aXsd
     *        The XML Schema validation. May be <code>null</code>.
     * @param aSchematron
     *        The Schematron validation. May be <code>null</code>.
     * @return The document. Never <code>null</code>.
     */
    @NonNull
    public static Document of (@NonNull final MutationResult aResult,
                               @NonNull @Nonempty final String sFile,
                               @Nullable final XsdCheck aXsd,
                               @Nullable final SchematronCheck aSchematron)
    {
      final ICommonsList <Mutation> aMutations = new CommonsArrayList <> ();
      for (final MutationResult.AppliedMutation aApplied : aResult.getAllAppliedMutations ())
        aMutations.add (new Mutation (aApplied.declaration ().getIndex (),
                                      aApplied.variantIndex (),
                                      aApplied.variantName (),
                                      aApplied.knownInvalid (),
                                      aApplied.recomputed ()));
      return new Document (sFile,
                           aMutations,
                           aResult.getSchemaExpectation (),
                           aResult.isSchemaExpectationDerived (),
                           aXsd,
                           aSchematron);
    }
  }

  /**
   * The counters of the run.
   *
   * @param inputs
   *        The number of inputs.
   * @param failedInputs
   *        The number of inputs with analysis errors (they create no documents).
   * @param documents
   *        The number of created documents.
   * @param expectationsNotMet
   *        The number of validated documents that do not meet their XML Schema or Schematron
   *        expectation.
   */
  public record Summary (@Nonnegative int inputs,
                         @Nonnegative int failedInputs,
                         @Nonnegative long documents,
                         @Nonnegative long expectationsNotMet)
  {}

  /**
   * The part of the report for one input. Created from the analysis; the base document validation
   * and the documents are added while they are created.
   *
   * @author Philip Helger
   */
  @NotThreadSafe
  public static final class Input
  {
    private final String m_sFile;
    private final String m_sBaseName;
    private final long m_nSeed;
    private final ESeedSource m_eSeedSource;
    private final String m_sNotation;
    private final EXPathVersion m_eXPathVersion;
    private final boolean m_bFailed;
    private final ICommonsList <Message> m_aMessages = new CommonsArrayList <> ();
    private final ICommonsList <Declaration> m_aDeclarations = new CommonsArrayList <> ();
    private XsdCheck m_aBaseDocument;
    private SchematronCheck m_aBaseDocumentSchematron;
    private final ICommonsList <Document> m_aDocuments = new CommonsArrayList <> ();

    /**
     * Constructor
     *
     * @param sFile
     *        The input path as given. May neither be <code>null</code> nor empty.
     * @param sBaseName
     *        The prefix of the created documents. May neither be <code>null</code> nor empty.
     * @param aAnalysis
     *        The analysis of the input. May not be <code>null</code>.
     */
    public Input (@NonNull @Nonempty final String sFile,
                  @NonNull @Nonempty final String sBaseName,
                  @NonNull final XmlPermAnalysis aAnalysis)
    {
      ValueEnforcer.notEmpty (sFile, "File");
      ValueEnforcer.notEmpty (sBaseName, "BaseName");
      ValueEnforcer.notNull (aAnalysis, "Analysis");
      m_sFile = sFile;
      m_sBaseName = sBaseName;
      m_nSeed = aAnalysis.getSeed ();
      m_eSeedSource = aAnalysis.getSeedSource ();
      m_sNotation = aAnalysis.getNotation ();
      m_eXPathVersion = aAnalysis.getXPathVersion ();
      m_bFailed = aAnalysis.hasErrors ();
      for (final IError aError : aAnalysis.getErrorList ())
        m_aMessages.add (Message.of (aError));
      for (final MutationDeclaration aDecl : aAnalysis.getAllDeclarations ())
        m_aDeclarations.add (Declaration.of (aDecl));
    }

    /** @return The input path as given. Never <code>null</code>. */
    @NonNull
    @Nonempty
    public String getFile ()
    {
      return m_sFile;
    }

    /** @return The prefix of the created documents. Never <code>null</code>. */
    @NonNull
    @Nonempty
    public String getBaseName ()
    {
      return m_sBaseName;
    }

    /** @return The seed that was used. */
    public long getSeed ()
    {
      return m_nSeed;
    }

    /** @return Where the seed comes from. Never <code>null</code>. */
    @NonNull
    public ESeedSource getSeedSource ()
    {
      return m_eSeedSource;
    }

    /** @return The target selected by the document declaration, <code>null</code> if none. */
    @Nullable
    public String getNotation ()
    {
      return m_sNotation;
    }

    /** @return The XPath version of the <code>xpath</code> expressions. Never <code>null</code>. */
    @NonNull
    public EXPathVersion getXPathVersion ()
    {
      return m_eXPathVersion;
    }

    /** @return <code>true</code> if the analysis had errors, so no documents were created. */
    public boolean isFailed ()
    {
      return m_bFailed;
    }

    /** @return The warnings and errors of the analysis. Never <code>null</code>. */
    @NonNull
    @ReturnsMutableCopy
    public ICommonsList <Message> getAllMessages ()
    {
      return m_aMessages.getClone ();
    }

    /** @return The declarations. Never <code>null</code>. */
    @NonNull
    @ReturnsMutableCopy
    public ICommonsList <Declaration> getAllDeclarations ()
    {
      return m_aDeclarations.getClone ();
    }

    /** @return The validation of the input without mutations, <code>null</code> if none. */
    @Nullable
    public XsdCheck getBaseDocument ()
    {
      return m_aBaseDocument;
    }

    /**
     * @param aBaseDocument
     *        The validation of the input without mutations. May be <code>null</code>.
     * @return this for chaining
     */
    @NonNull
    public Input setBaseDocument (@Nullable final XsdCheck aBaseDocument)
    {
      m_aBaseDocument = aBaseDocument;
      return this;
    }

    /** @return The Schematron validation of the input without mutations, <code>null</code> if none. */
    @Nullable
    public SchematronCheck getBaseDocumentSchematron ()
    {
      return m_aBaseDocumentSchematron;
    }

    /**
     * @param aBaseDocumentSchematron
     *        The Schematron validation of the input without mutations. May be <code>null</code>.
     * @return this for chaining
     */
    @NonNull
    public Input setBaseDocumentSchematron (@Nullable final SchematronCheck aBaseDocumentSchematron)
    {
      m_aBaseDocumentSchematron = aBaseDocumentSchematron;
      return this;
    }

    /** @return The created documents. Never <code>null</code>. */
    @NonNull
    @ReturnsMutableCopy
    public ICommonsList <Document> getAllDocuments ()
    {
      return m_aDocuments.getClone ();
    }

    /**
     * @param aDocument
     *        The created document. May not be <code>null</code>.
     * @return this for chaining
     */
    @NonNull
    public Input addDocument (@NonNull final Document aDocument)
    {
      ValueEnforcer.notNull (aDocument, "Document");
      m_aDocuments.add (aDocument);
      return this;
    }

    @Override
    public String toString ()
    {
      return new ToStringGenerator (null).append ("File", m_sFile)
                                         .append ("Seed", m_nSeed)
                                         .append ("Documents", m_aDocuments.size ())
                                         .getToString ();
    }
  }

  private final Settings m_aSettings;
  private final ICommonsList <Input> m_aInputs = new CommonsArrayList <> ();

  /**
   * Constructor
   *
   * @param aSettings
   *        The settings of the run. May not be <code>null</code>.
   */
  public XmlPermReport (@NonNull final Settings aSettings)
  {
    ValueEnforcer.notNull (aSettings, "Settings");
    m_aSettings = aSettings;
  }

  /**
   * @return The XMLPerm version that created the report. Never <code>null</code>.
   */
  @NonNull
  @Nonempty
  public String getXmlPermVersion ()
  {
    return CXmlPermVersion.BUILD_VERSION;
  }

  /** @return The settings of the run. Never <code>null</code>. */
  @NonNull
  public Settings getSettings ()
  {
    return m_aSettings;
  }

  /** @return The inputs in processing order. Never <code>null</code>. */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <Input> getAllInputs ()
  {
    return m_aInputs.getClone ();
  }

  /**
   * @param aInput
   *        The input to add. May not be <code>null</code>.
   * @return this for chaining
   */
  @NonNull
  public XmlPermReport addInput (@NonNull final Input aInput)
  {
    ValueEnforcer.notNull (aInput, "Input");
    m_aInputs.add (aInput);
    return this;
  }

  /**
   * @return The counters, computed from the inputs. Never <code>null</code>.
   */
  @NonNull
  public Summary getSummary ()
  {
    int nFailed = 0;
    long nDocuments = 0;
    long nNotMet = 0;
    for (final Input aInput : m_aInputs)
    {
      if (aInput.isFailed ())
        nFailed++;
      final List <Document> aDocs = aInput.m_aDocuments;
      nDocuments += aDocs.size ();
      for (final Document aDoc : aDocs)
        if (aDoc.xsd () != null && !aDoc.xsd ().expectationMet () ||
            aDoc.schematron () != null && !aDoc.schematron ().expectationMet ())
          nNotMet++;
    }
    return new Summary (m_aInputs.size (), nFailed, nDocuments, nNotMet);
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Settings", m_aSettings).append ("Inputs", m_aInputs).getToString ();
  }
}

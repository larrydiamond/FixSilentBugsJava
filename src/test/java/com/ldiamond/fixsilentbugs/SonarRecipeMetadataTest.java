package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openrewrite.Recipe;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Each recipe that fixes a SonarQube rule names the rule in its tags, so it can be found from the Sonar issue.
 */
class SonarRecipeMetadataTest {

    static Stream<Arguments> recipes() {
        return Stream.of(
                Arguments.of(new CompareToResultsShouldNotBeCheckedForSpecificValues(), "RSPEC-S2200"),
                Arguments.of(new CompareToShouldNotReturnIntegerMinValue(), "RSPEC-S2167"),
                Arguments.of(new BigDecimalEqualsShouldBeCompareTo(), "RSPEC-S9351"),
                Arguments.of(new ImmutableCollectionFactoriesShouldNotHaveDuplicates(), "RSPEC-S9361"),
                Arguments.of(new BareDotShouldNotBeUsedAsRegex(), "RSPEC-S9353"),
                Arguments.of(new PipeAndFileSeparatorShouldBeQuotedInRegex(), "RSPEC-S2639"),
                Arguments.of(new ToStringShouldNotReturnNull(), "RSPEC-S2225"),
                Arguments.of(new CreatedExceptionsShouldBeThrown(), "RSPEC-S3984"),
                Arguments.of(new RandomIntegersShouldUseNextInt(), "RSPEC-S2140"),
                Arguments.of(new HardCodedMathConstantsShouldUseMathFields(), "RSPEC-S9133"),
                Arguments.of(new RequestMappingMethodsMustNotBePrivate(), "RSPEC-S3751"),
                Arguments.of(new ConfigurationClassesMustNotBeFinal(), "RSPEC-S9021"),
                Arguments.of(new JpaEntitiesMustNotBeFinal(), "RSPEC-S8947"),
                Arguments.of(new TransactionalMethodsShouldRollBackForCheckedExceptions(), "RSPEC-S8989"),
                Arguments.of(new RemoveResponseBodyInRestController(), "RSPEC-S6837"),
                Arguments.of(new BeanValidationConstraintsShouldNotBeOnStaticFields(), "RSPEC-S8954"),
                Arguments.of(new TestMethodsShouldNotHaveCompetingAnnotations(), "RSPEC-S5967"),
                Arguments.of(new VolatileCompoundOperationsShouldUseAtomics(), "RSPEC-S3078"),
                Arguments.of(new DoubleCheckedLockingShouldAssignLast(), "RSPEC-S3064"),
                Arguments.of(new OverridesOfSynchronizedMethodsShouldBeSynchronized(), "RSPEC-S3551"),
                Arguments.of(new GettersAndSettersShouldBeSynchronizedInPairs(), "RSPEC-S2886"),
                Arguments.of(new ReadObjectShouldNotBeSynchronized(), "RSPEC-S2675"),
                Arguments.of(new ScheduledThreadPoolMaximumSizeShouldNotBeSet(), "RSPEC-S9132"),
                Arguments.of(new RedundantRegexQuantifiersShouldBeRemoved(), "RSPEC-S6396"),
                Arguments.of(new RegexQuantifiersAndClassesShouldBeConcise(), "RSPEC-S6353"),
                Arguments.of(new SingleCharacterClassesShouldBeReplaced(), "RSPEC-S6397"),
                Arguments.of(new SuperfluousNonCapturingGroupsShouldBeRemoved(), "RSPEC-S6395"),
                Arguments.of(new EmptyRegexGroupsShouldBeRemoved(), "RSPEC-S6331"),
                Arguments.of(new DuplicateCharactersInRegexClassesShouldBeRemoved(), "RSPEC-S5869"),
                Arguments.of(new SingleCharacterAlternationsShouldBeClasses(), "RSPEC-S6035"),
                Arguments.of(new RepeatedRegexSpacesShouldUseQuantifier(), "RSPEC-S6326"),
                Arguments.of(new RedundantRegexAlternativesShouldBeRemoved(), "RSPEC-S5855"),
                Arguments.of(new CaseInsensitiveRegexShouldUseUnicodeCase(), "RSPEC-S5866"),
                Arguments.of(new RedundantRecordMembersShouldBeRemoved(), "RSPEC-S6207"),
                Arguments.of(new PermitsShouldBeOmittedForSubclassesInTheSameFile(), "RSPEC-S6217"),
                Arguments.of(new RecordsShouldNotSetSerialVersionUidToZero(), "RSPEC-S6219"),
                Arguments.of(new ArrowCasesShouldNotEndWithBreak(), "RSPEC-S6205"),
                Arguments.of(new FloatLiteralsShouldNotBeCastFromDouble(), "RSPEC-S9386"),
                Arguments.of(new ArrayInitializersShouldUseShorthand(), "RSPEC-S9439"),
                Arguments.of(new QualifiedThisShouldNotBeUsedUnnecessarily(), "RSPEC-S9434"),
                Arguments.of(new RedundantAbstractMethodsShouldBeRemoved(), "RSPEC-S3038"),
                Arguments.of(new RedundantSupertypesShouldBeRemoved(), "RSPEC-S1939"),
                Arguments.of(new RemaindersOfHashCodesAndRandomNumbersShouldUseFloorMod(), "RSPEC-S2676"),
                Arguments.of(new OddnessChecksShouldWorkForNegativeNumbers(), "RSPEC-S2197"),
                Arguments.of(new NaNShouldBeCheckedWithIsNaN(), "RSPEC-S9147"),
                Arguments.of(new ArithmeticShouldBeWidenedBeforeItIsDone(), "RSPEC-S2184"),
                Arguments.of(new ComparisonsShouldNotSubtract(), "RSPEC-S9354"),
                Arguments.of(new StringsShouldBeComparedWithCharSequencesUsingContentEquals(), "RSPEC-S9394"),
                Arguments.of(new InputStreamReadShouldReturnUnsignedBytes(), "RSPEC-S4517"),
                Arguments.of(new IteratorNextShouldThrowNoSuchElementException(), "RSPEC-S2272"),
                Arguments.of(new WaitShouldBeCalledInALoop(), "RSPEC-S2274"),
                Arguments.of(new ScheduledThreadPoolsShouldHaveCoreThreads(), "RSPEC-S2122"),
                Arguments.of(new StringsShouldBeParsedIntoPrimitives(), "RSPEC-S2130"),
                Arguments.of(new ValuesShouldNotBeBoxedOnlyToBeUnboxed(), "RSPEC-S2153"),
                Arguments.of(new ObjectsShouldNotBeCreatedOnlyToGetTheirClass(), "RSPEC-S2133"),
                Arguments.of(new ThreadLocalsShouldUseWithInitial(), "RSPEC-S4065"),
                Arguments.of(new NullSafeEqualityShouldUseObjectsEquals(), "RSPEC-S9390"),
                Arguments.of(new SimpleStringFormatsShouldBeConcatenations(), "RSPEC-S9397"),
                Arguments.of(new StringBuilderEmptinessShouldUseIsEmpty(), "RSPEC-S3033"),
                Arguments.of(new CollectionsShouldNotBeStreamedOnlyForForEach(), "RSPEC-S3706"),
                Arguments.of(new HashCollectionsShouldBeSizedWithFactoryMethods(), "RSPEC-S6485"),
                Arguments.of(new MonthsAndDaysOfWeekShouldUseEnums(), "RSPEC-S8694"),
                Arguments.of(new CurrentTimesShouldBeCreatedDirectly(), "RSPEC-S8695"),
                Arguments.of(new SwitchCasesShouldUseCommaSeparatedLabels(), "RSPEC-S6208"),
                Arguments.of(new RedundantRangeChecksShouldBeRemoved(), "RSPEC-S9392"),
                Arguments.of(new ControlCharactersInLiteralsShouldBeEscaped(), "RSPEC-S2479"),
                Arguments.of(new EqualsParametersShouldNotBeNonnull(), "RSPEC-S4454"),
                Arguments.of(new ControllersWithResponseBodyShouldBeRestControllers(), "RSPEC-S6833"));
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void namesItsSonarRule(Recipe recipe, String rule) {
        assertEquals(1, recipe.getTags().size());
        assertTrue(recipe.getTags().contains(rule));
        assertFalse(recipe.getDisplayName().isBlank());
        assertTrue(recipe.getDescription().endsWith("."), recipe.getDescription());
    }
}

package com.os4.musiccover.pixel;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneCardDataTest {
    private record Data(Integer instanceId,String packageName,String token) {}
    private record Session(Data $dataModel) {}
    private record OldCard(String title,Session $session) {}
    private record Card(String title,Integer $sessionKey,String $cardPackageName) {}
    private record State(List<?> entries) { List<?> toList() { return entries; } }
    private record Repository(State _currentMedia) {}
    private record Interactor(Repository repository) {}
    private record Model(Interactor interactor) {}

    private static Model model(Object... entries) {
        return new Model(new Interactor(new Repository(new State(List.of(entries)))));
    }

    private final Data first=new Data(1010,"player","a");
    private final Data second=new Data(2020,"player","b");
    private final Card page=new Card("song",2020,"player");

    @Test public void oldCardStillFollowsDirectSession() throws Exception {
        SceneCardData adapter=new SceneCardData(Model.class,OldCard.class,null);
        assertFalse(adapter.indexed());
        OldCard old=new OldCard("song",new Session(first));
        assertSame(first,adapter.source(model(second),old));
        assertEquals("player",adapter.packageName(old,first));
        assertNull(adapter.source(model(first),new OldCard("song",null)));
    }

    @Test public void devCardMatchesKeyAcrossReorderingAndSuggestions() throws Exception {
        SceneCardData adapter=new SceneCardData(Model.class,Card.class,Data.class);
        assertTrue(adapter.indexed());
        assertSame(second,adapter.source(model(first,"suggestion",second),page));
        assertSame(second,adapter.source(model(second,first),page));
        assertEquals("b",adapter.token.get(adapter.source(model(second),page)));
        assertEquals("player",adapter.packageName(page,null));
    }

    @Test public void replacedOrAmbiguousCardDoesNotBorrowAnotherToken() throws Exception {
        SceneCardData adapter=new SceneCardData(Model.class,Card.class,Data.class);
        assertNull(adapter.source(model(first),page));
        assertNull(adapter.source(model(new Data(2020,"other","different")),page));
        assertNull(adapter.source(model(second,new Data(2020,"player","duplicate")),page));
        assertNull(adapter.source(model(first),new Card("song",null,"player")));
        assertNull(adapter.source(model(second),new Card("song",2020,null)));
        assertNull(adapter.source(model(second),new Card("song",2020,"")));
        assertNull(adapter.source(new Model(null),page));
    }

    private static class Behavior {}
    private static class Modifier {}
    private static class Composer {}
    private static class Stable {
        static void CardCarousel(Model m,int style,Behavior b,int fn,Modifier x,int a,int d,int e,
                                 int scope,int shape,Composer c,int changed) {}
    }
    private static class Preview {
        static void CardCarousel(Model m,int style,Behavior b,int fn,Modifier x,int a,int d,int e,
                                 int scope,int shape,Composer c,int changed,int extra) {}
    }
    private static class Unrelated {
        static void CardCarousel(Model m,int style,Behavior b,Modifier x,int fn,int a,int d,int e,
                                 int scope,int shape,Composer c,int changed,int extra) {}
        static void CardCarousel(Model m,int style,Behavior b,int fn,Modifier x,int a,int d,int e,
                                 int scope,int shape,Composer c,int changed,boolean extra) {}
    }
    private static int params(Class<?> type) throws NoSuchMethodException {
        return SceneRoute.carousel(type,Model.class,Behavior.class,Modifier.class,Composer.class).getParameterCount();
    }
    @Test public void acceptsComposeMasksOnlyWithVerifiedMediaSlots() throws Exception {
        assertEquals(12,params(Stable.class));
        assertEquals(13,params(Preview.class));
        assertThrows(NoSuchMethodException.class,()->params(Unrelated.class));
    }
}
